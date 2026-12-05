package kz.bizflow.inventory.service;

import kz.bizflow.common.csv.CsvTable;
import kz.bizflow.common.csv.ImportReport;
import kz.bizflow.inventory.domain.Category;
import kz.bizflow.inventory.domain.Product;
import kz.bizflow.inventory.repository.CategoryRepository;
import kz.bizflow.inventory.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Импорт номенклатуры из CSV (Excel «Сохранить как → CSV»). Ускоряет переход МСП с электронных таблиц:
 * товары сопоставляются по артикулу — новые создаются, существующие обновляются. Строки с ошибками
 * пропускаются, остальные загружаются; в режиме проверки (dryRun) изменения не сохраняются.
 *
 * <p>Закупочная цена задаёт себестоимость только для новых товаров: у существующих себестоимость
 * формируется приходами по средневзвешенному методу и импортом не перезаписывается.</p>
 */
@Service
public class ProductImportService {

    static final String SKU = "Артикул|sku";
    static final String NAME = "Наименование|name";
    static final String CATEGORY = "Категория|category";
    static final String UNIT = "Ед. изм.|Единица|unit";
    static final String BARCODE = "Штрихкод|barcode";
    static final String PURCHASE = "Цена закупки|purchase_price";
    static final String SALE = "Цена продажи|sale_price";
    static final String MIN_STOCK = "Мин. остаток|min_stock";
    static final String ACTIVE = "Активен|active";
    static final String DESCRIPTION = "Описание|description";

    private final ProductRepository products;
    private final CategoryRepository categories;

    public ProductImportService(ProductRepository products, CategoryRepository categories) {
        this.products = products;
        this.categories = categories;
    }

    @Transactional
    public ImportReport.Result importCsv(byte[] content, boolean dryRun) {
        CsvTable table = CsvTable.parse(content);
        table.require(SKU, NAME);
        ImportReport report = new ImportReport();
        Map<String, Long> categoryIds = new HashMap<>();
        Set<String> seenSku = new HashSet<>();
        Set<String> seenBarcodes = new HashSet<>();

        for (CsvTable.Row row : table.rows()) {
            try {
                String sku = row.required(SKU).toUpperCase(Locale.ROOT);
                if (sku.length() > 50) {
                    throw new CsvTable.RowException("Артикул длиннее 50 символов");
                }
                if (!seenSku.add(sku)) {
                    throw new CsvTable.RowException("Артикул " + sku + " повторяется в файле");
                }
                String name = row.required(NAME);
                if (name.length() > 200) {
                    throw new CsvTable.RowException("Наименование длиннее 200 символов");
                }
                BigDecimal sale = nonNegative(row.decimal(SALE, null), "Цена продажи");
                BigDecimal purchase = nonNegative(row.decimal(PURCHASE, null), "Цена закупки");
                BigDecimal minStock = nonNegative(row.decimal(MIN_STOCK, null), "Мин. остаток");
                Boolean active = row.bool(ACTIVE, null);
                String unit = row.get(UNIT);
                if (unit != null && unit.length() > 20) {
                    throw new CsvTable.RowException("Единица измерения длиннее 20 символов");
                }
                String barcode = row.get(BARCODE);

                Optional<Product> existing = products.findBySkuIgnoreCase(sku);
                if (barcode != null) {
                    if (barcode.length() > 50 || !seenBarcodes.add(barcode)) {
                        throw new CsvTable.RowException("Штрихкод " + barcode + " повторяется или слишком длинный");
                    }
                    Optional<Product> owner = products.findByBarcode(barcode);
                    if (owner.isPresent() && (existing.isEmpty() || !owner.get().getId().equals(existing.get().getId()))) {
                        throw new CsvTable.RowException("Штрихкод " + barcode + " уже принадлежит товару " + owner.get().getSku());
                    }
                }

                Product p = existing.orElseGet(Product::new);
                boolean created = existing.isEmpty();
                if (created) {
                    if (sale == null) {
                        throw new CsvTable.RowException("Для нового товара обязательна цена продажи");
                    }
                    p.setSku(sku);
                    p.setUnit("шт");
                    p.setPurchasePrice(purchase == null ? BigDecimal.ZERO : purchase);
                    p.setMinStock(BigDecimal.ZERO);
                }
                p.setName(name);
                if (unit != null) {
                    p.setUnit(unit);
                }
                if (barcode != null) {
                    p.setBarcode(barcode);
                }
                if (sale != null) {
                    p.setSalePrice(sale);
                }
                if (minStock != null) {
                    p.setMinStock(minStock);
                }
                if (active != null) {
                    p.setActive(active);
                }
                String category = row.get(CATEGORY);
                if (category != null) {
                    p.setCategoryId(categoryId(category, categoryIds));
                }
                String description = row.get(DESCRIPTION);
                if (description != null) {
                    p.setDescription(description);
                }
                products.save(p);
                if (created) {
                    report.created();
                } else {
                    report.updated();
                }
            } catch (CsvTable.RowException e) {
                report.failed(row.line(), e.getMessage());
            }
        }
        if (dryRun) {
            // режим проверки: всё посчитано, но ничего не сохраняется
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
        }
        return report.result(dryRun);
    }

    /** Шаблон файла для заполнения в Excel: UTF-8 с BOM и разделителем «;». */
    public byte[] template() {
        String csv = "﻿Артикул;Наименование;Категория;Ед. изм.;Штрихкод;Цена закупки;Цена продажи;Мин. остаток;Активен;Описание\r\n"
                + "CHM-010;Гель для стирки 2 л;Бытовая химия;шт;4600123000103;2100;2900;20;да;\r\n"
                + "FOD-010;Рис длиннозёрный 1 кг;Продукты;шт;;520;750;50;да;Поставка раз в неделю\r\n";
        return csv.getBytes(StandardCharsets.UTF_8);
    }

    private Long categoryId(String name, Map<String, Long> cache) {
        if (name.length() > 100) {
            throw new CsvTable.RowException("Название категории длиннее 100 символов");
        }
        return cache.computeIfAbsent(name.toLowerCase(Locale.ROOT), key -> categories.findByNameIgnoreCase(name)
                .map(Category::getId)
                .orElseGet(() -> {
                    Category c = new Category();
                    c.setName(name);
                    return categories.save(c).getId();
                }));
    }

    private static BigDecimal nonNegative(BigDecimal value, String column) {
        if (value != null && value.signum() < 0) {
            throw new CsvTable.RowException("Колонка «" + column + "» не может быть отрицательной");
        }
        return value;
    }
}
