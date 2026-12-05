package kz.bizflow.inventory.service;

import kz.bizflow.common.web.ApiException;
import kz.bizflow.common.web.PageResponse;
import kz.bizflow.inventory.domain.Category;
import kz.bizflow.inventory.domain.Product;
import kz.bizflow.inventory.domain.Stock;
import kz.bizflow.inventory.domain.Warehouse;
import kz.bizflow.inventory.repository.CategoryRepository;
import kz.bizflow.inventory.repository.ProductRepository;
import kz.bizflow.inventory.repository.StockRepository;
import kz.bizflow.inventory.repository.WarehouseRepository;
import kz.bizflow.inventory.web.InventoryDtos.CategoryRequest;
import kz.bizflow.inventory.web.InventoryDtos.ProductDto;
import kz.bizflow.inventory.web.InventoryDtos.ProductInfo;
import kz.bizflow.inventory.web.InventoryDtos.ProductRequest;
import kz.bizflow.inventory.web.InventoryDtos.StockDto;
import kz.bizflow.inventory.web.InventoryDtos.WarehouseDto;
import kz.bizflow.inventory.web.InventoryDtos.WarehouseRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Справочники: номенклатура, категории, склады; просмотр остатков. */
@Service
public class CatalogService {

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final WarehouseRepository warehouses;
    private final StockRepository stock;

    public CatalogService(ProductRepository products, CategoryRepository categories, WarehouseRepository warehouses,
                          StockRepository stock) {
        this.products = products;
        this.categories = categories;
        this.warehouses = warehouses;
        this.stock = stock;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductDto> search(String q, Long categoryId, Boolean active, Pageable pageable) {
        Map<Long, String> catNames = categoryNames();
        return PageResponse.of(products.findAll(ProductRepository.filter(q, categoryId, active), pageable),
                p -> toDto(p, catNames));
    }

    @Transactional(readOnly = true)
    public ProductDto get(Long id) {
        return toDto(product(id), categoryNames());
    }

    @Transactional
    public ProductDto create(ProductRequest req) {
        if (products.findBySkuIgnoreCase(req.sku()).isPresent()) {
            throw ApiException.conflict("DUPLICATE_SKU", "Товар с артикулом " + req.sku() + " уже существует");
        }
        Product p = new Product();
        apply(p, req);
        return toDto(products.save(p), categoryNames());
    }

    @Transactional
    public ProductDto update(Long id, ProductRequest req) {
        Product p = product(id);
        if (products.existsBySkuIgnoreCaseAndIdNot(req.sku(), id)) {
            throw ApiException.conflict("DUPLICATE_SKU", "Артикул " + req.sku() + " уже используется");
        }
        apply(p, req);
        return toDto(p, categoryNames());
    }

    private void apply(Product p, ProductRequest req) {
        if (req.categoryId() != null && !categories.existsById(req.categoryId())) {
            throw ApiException.notFound("Категория", req.categoryId());
        }
        p.setSku(req.sku().trim().toUpperCase());
        p.setName(req.name().trim());
        p.setCategoryId(req.categoryId());
        p.setUnit(req.unit());
        p.setBarcode(req.barcode() == null || req.barcode().isBlank() ? null : req.barcode().trim());
        p.setPurchasePrice(req.purchasePrice());
        p.setSalePrice(req.salePrice());
        p.setMinStock(req.minStock());
        if (req.active() != null) {
            p.setActive(req.active());
        }
        p.setDescription(req.description());
    }

    @Transactional(readOnly = true)
    public List<ProductInfo> info(Collection<Long> ids) {
        return products.findAllById(ids).stream()
                .map(p -> new ProductInfo(p.getId(), p.getSku(), p.getName(), p.getUnit(), p.getSalePrice(),
                        p.getPurchasePrice(), stock.totalAvailable(p.getId()), p.isActive()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProductInfo> infoBySku(Collection<String> skus) {
        return info(skus.stream().map(sku -> products.findBySkuIgnoreCase(sku).map(Product::getId).orElse(null))
                .filter(java.util.Objects::nonNull).toList());
    }

    @Transactional(readOnly = true)
    public List<Category> categories() {
        return categories.findAllByOrderByNameAsc();
    }

    @Transactional
    public Category createCategory(CategoryRequest req) {
        Category c = new Category();
        c.setName(req.name().trim());
        c.setParentId(req.parentId());
        return categories.save(c);
    }

    @Transactional(readOnly = true)
    public List<WarehouseDto> warehouses() {
        return warehouses.findAllByOrderByCodeAsc().stream().map(WarehouseDto::from).toList();
    }

    @Transactional
    public WarehouseDto saveWarehouse(Long id, WarehouseRequest req) {
        Warehouse w;
        if (id == null) {
            if (warehouses.existsByCodeIgnoreCase(req.code())) {
                throw ApiException.conflict("DUPLICATE_CODE", "Склад с кодом " + req.code() + " уже существует");
            }
            w = new Warehouse();
        } else {
            w = warehouses.findById(id).orElseThrow(() -> ApiException.notFound("Склад", id));
        }
        w.setCode(req.code().trim().toUpperCase());
        w.setName(req.name().trim());
        w.setAddress(req.address());
        if (req.active() != null) {
            w.setActive(req.active());
        }
        return WarehouseDto.from(warehouses.save(w));
    }

    /** Остатки с фильтрами; стоимость запаса = количество × средневзвешенная себестоимость. */
    @Transactional(readOnly = true)
    public List<StockDto> stock(Long warehouseId, String q, boolean onlyLow) {
        List<Stock> rows = warehouseId != null ? stock.findByWarehouseId(warehouseId) : stock.findAll();
        Map<Long, Product> productMap = products.findAllById(rows.stream().map(Stock::getProductId).distinct().toList())
                .stream().collect(Collectors.toMap(Product::getId, Function.identity()));
        Map<Long, String> whNames = warehouses.findAll().stream()
                .collect(Collectors.toMap(Warehouse::getId, Warehouse::getName));
        String needle = q == null ? "" : q.trim().toLowerCase();
        return rows.stream()
                .filter(s -> productMap.containsKey(s.getProductId()))
                .filter(s -> {
                    Product p = productMap.get(s.getProductId());
                    return needle.isEmpty() || p.getName().toLowerCase().contains(needle)
                            || p.getSku().toLowerCase().contains(needle);
                })
                .map(s -> {
                    Product p = productMap.get(s.getProductId());
                    return new StockDto(p.getId(), p.getSku(), p.getName(), p.getUnit(), s.getWarehouseId(),
                            whNames.get(s.getWarehouseId()), s.getQuantity(), s.getReserved(), s.available(),
                            p.getMinStock(), s.getQuantity().multiply(p.getPurchasePrice()).setScale(2, RoundingMode.HALF_UP));
                })
                .filter(d -> !onlyLow || d.available().compareTo(d.minStock()) <= 0)
                .sorted(Comparator.comparing(StockDto::productName))
                .toList();
    }

    Product product(Long id) {
        return products.findById(id).orElseThrow(() -> ApiException.notFound("Товар", id));
    }

    private ProductDto toDto(Product p, Map<Long, String> catNames) {
        BigDecimal total = stock.totalQuantity(p.getId());
        BigDecimal available = stock.totalAvailable(p.getId());
        return ProductDto.from(p, p.getCategoryId() == null ? null : catNames.get(p.getCategoryId()), total, available);
    }

    private Map<Long, String> categoryNames() {
        return categories.findAll().stream().collect(Collectors.toMap(Category::getId, Category::getName));
    }
}
