package kz.bizflow.inventory.config;

import kz.bizflow.inventory.domain.Category;
import kz.bizflow.inventory.domain.Product;
import kz.bizflow.inventory.domain.StockMovement;
import kz.bizflow.inventory.domain.Warehouse;
import kz.bizflow.inventory.repository.CategoryRepository;
import kz.bizflow.inventory.repository.ProductRepository;
import kz.bizflow.inventory.repository.WarehouseRepository;
import kz.bizflow.inventory.service.StockService;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;

/** Демонстрационный ассортимент торговой компании (бытовая химия, продукты, канцтовары). */
@Configuration
@ConditionalOnProperty(name = "bizflow.demo-data", havingValue = "true")
public class InventoryDemoData {

    @Bean
    public ApplicationRunner inventorySeeder(ProductRepository products, CategoryRepository categories,
                                             WarehouseRepository warehouses, StockService stockService,
                                             TransactionTemplate tx) {
        return args -> tx.executeWithoutResult(s -> {
            if (products.count() > 0) {
                return;
            }
            Warehouse main = warehouse(warehouses, "WH-01", "Основной склад", "г. Алматы, ул. Рыскулова, 72");
            Warehouse shop = warehouse(warehouses, "WH-02", "Магазин (торговый зал)", "г. Алматы, пр. Абая, 150");

            Category chem = category(categories, "Бытовая химия");
            Category food = category(categories, "Продукты питания");
            Category office = category(categories, "Канцелярские товары");

            Object[][] items = {
                    {"CHM-001", "Средство для мытья посуды 1 л", chem, "шт", 520, 890, 40, 150},
                    {"CHM-002", "Стиральный порошок 3 кг", chem, "шт", 2150, 3290, 20, 60},
                    {"CHM-003", "Средство для стёкол 500 мл", chem, "шт", 610, 990, 25, 18},
                    {"FOD-001", "Рис длиннозёрный 5 кг", food, "упак", 2400, 3450, 30, 120},
                    {"FOD-002", "Масло подсолнечное 1 л", food, "шт", 780, 1150, 50, 200},
                    {"FOD-003", "Чай чёрный пакетированный 100 шт", food, "упак", 1350, 1990, 30, 25},
                    {"FOD-004", "Сахар 1 кг", food, "кг", 390, 560, 100, 400},
                    {"OFC-001", "Бумага А4 500 листов", office, "упак", 1900, 2750, 40, 90},
                    {"OFC-002", "Ручка шариковая синяя", office, "шт", 60, 150, 200, 1000},
                    {"OFC-003", "Папка-регистратор 75 мм", office, "шт", 650, 1100, 30, 12},
            };
            for (Object[] it : items) {
                Product p = new Product();
                p.setSku((String) it[0]);
                p.setName((String) it[1]);
                p.setCategoryId(((Category) it[2]).getId());
                p.setUnit((String) it[3]);
                p.setPurchasePrice(BigDecimal.valueOf((Integer) it[4]));
                p.setSalePrice(BigDecimal.valueOf((Integer) it[5]));
                p.setMinStock(BigDecimal.valueOf((Integer) it[6]));
                products.save(p);
                BigDecimal qty = BigDecimal.valueOf((Integer) it[7]);
                stockService.receive(StockMovement.Type.RECEIPT, p.getId(), main.getId(), qty, p.getPurchasePrice(),
                        "INIT", "Ввод начальных остатков");
                stockService.receive(StockMovement.Type.RECEIPT, p.getId(), shop.getId(),
                        qty.divide(BigDecimal.TEN, 0, java.math.RoundingMode.DOWN).max(BigDecimal.ONE),
                        p.getPurchasePrice(), "INIT", "Ввод начальных остатков");
            }
        });
    }

    private static Warehouse warehouse(WarehouseRepository repo, String code, String name, String address) {
        Warehouse w = new Warehouse();
        w.setCode(code);
        w.setName(name);
        w.setAddress(address);
        return repo.save(w);
    }

    private static Category category(CategoryRepository repo, String name) {
        Category c = new Category();
        c.setName(name);
        return repo.save(c);
    }
}
