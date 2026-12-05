package kz.bizflow.inventory.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.bizflow.common.web.PageResponse;
import kz.bizflow.inventory.domain.Category;
import kz.bizflow.inventory.domain.Product;
import kz.bizflow.inventory.domain.StockMovement;
import kz.bizflow.inventory.repository.ProductRepository;
import kz.bizflow.inventory.repository.StockMovementRepository;
import kz.bizflow.inventory.service.CatalogService;
import kz.bizflow.inventory.service.StockService;
import kz.bizflow.inventory.web.InventoryDtos.CategoryRequest;
import kz.bizflow.inventory.web.InventoryDtos.MovementDto;
import kz.bizflow.inventory.web.InventoryDtos.MovementRequest;
import kz.bizflow.inventory.web.InventoryDtos.ProductDto;
import kz.bizflow.inventory.web.InventoryDtos.ProductRequest;
import kz.bizflow.inventory.web.InventoryDtos.StockDto;
import kz.bizflow.inventory.web.InventoryDtos.WarehouseDto;
import kz.bizflow.inventory.web.InventoryDtos.WarehouseRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@Tag(name = "Склад: номенклатура, остатки, движения")
public class InventoryController {

    private final CatalogService catalog;
    private final StockService stockService;
    private final StockMovementRepository movements;
    private final ProductRepository products;

    public InventoryController(CatalogService catalog, StockService stockService, StockMovementRepository movements,
                               ProductRepository products) {
        this.catalog = catalog;
        this.stockService = stockService;
        this.movements = movements;
        this.products = products;
    }

    // ---------- товары ----------

    @GetMapping("/api/products")
    @PreAuthorize("hasAuthority('INVENTORY_READ') or hasAuthority('ORDER_READ') or hasAuthority('PURCHASE_READ')")
    public PageResponse<ProductDto> products(@RequestParam(required = false) String q,
                                             @RequestParam(required = false) Long categoryId,
                                             @RequestParam(required = false) Boolean active,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "50") int size) {
        return catalog.search(q, categoryId, active, PageRequest.of(page, Math.min(size, 200), Sort.by("name")));
    }

    @GetMapping("/api/products/{id}")
    @PreAuthorize("hasAuthority('INVENTORY_READ') or hasAuthority('ORDER_READ')")
    public ProductDto product(@PathVariable Long id) {
        return catalog.get(id);
    }

    @PostMapping("/api/products")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('INVENTORY_WRITE')")
    public ProductDto createProduct(@Valid @RequestBody ProductRequest req) {
        return catalog.create(req);
    }

    @PutMapping("/api/products/{id}")
    @PreAuthorize("hasAuthority('INVENTORY_WRITE')")
    public ProductDto updateProduct(@PathVariable Long id, @Valid @RequestBody ProductRequest req) {
        return catalog.update(id, req);
    }

    @GetMapping("/api/products/categories")
    @PreAuthorize("isAuthenticated()")
    public List<Category> categories() {
        return catalog.categories();
    }

    @PostMapping("/api/products/categories")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('INVENTORY_WRITE')")
    public Category createCategory(@Valid @RequestBody CategoryRequest req) {
        return catalog.createCategory(req);
    }

    // ---------- склады ----------

    @GetMapping("/api/warehouses")
    @PreAuthorize("isAuthenticated()")
    public List<WarehouseDto> warehouses() {
        return catalog.warehouses();
    }

    @PostMapping("/api/warehouses")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('INVENTORY_WRITE')")
    public WarehouseDto createWarehouse(@Valid @RequestBody WarehouseRequest req) {
        return catalog.saveWarehouse(null, req);
    }

    @PutMapping("/api/warehouses/{id}")
    @PreAuthorize("hasAuthority('INVENTORY_WRITE')")
    public WarehouseDto updateWarehouse(@PathVariable Long id, @Valid @RequestBody WarehouseRequest req) {
        return catalog.saveWarehouse(id, req);
    }

    // ---------- остатки и движения ----------

    @Operation(summary = "Остатки по складам (фильтр по складу, поиску, только ниже минимума)")
    @GetMapping("/api/stock")
    @PreAuthorize("hasAuthority('INVENTORY_READ')")
    public List<StockDto> stock(@RequestParam(required = false) Long warehouseId,
                                @RequestParam(required = false) String q,
                                @RequestParam(defaultValue = "false") boolean onlyLow) {
        return catalog.stock(warehouseId, q, onlyLow);
    }

    @Operation(summary = "Ручная складская операция: приход, возврат, расход, списание, перемещение")
    @PostMapping("/api/movements")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('INVENTORY_WRITE')")
    public MovementDto createMovement(@Valid @RequestBody MovementRequest req) {
        StockMovement m = stockService.manual(req);
        return MovementDto.from(m, products.findById(m.getProductId()).orElse(null));
    }

    @GetMapping("/api/movements")
    @PreAuthorize("hasAuthority('INVENTORY_READ')")
    @Transactional(readOnly = true)
    public PageResponse<MovementDto> movements(@RequestParam(required = false) Long productId,
                                               @RequestParam(required = false) StockMovement.Type type,
                                               @RequestParam(required = false) Long warehouseId,
                                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "50") int size) {
        Page<StockMovement> result = movements.findAll(
                StockMovementRepository.filter(productId, type, warehouseId, from, to),
                PageRequest.of(page, Math.min(size, 200), Sort.by(Sort.Direction.DESC, "createdAt")));
        Map<Long, Product> map = products.findAllById(result.getContent().stream()
                        .map(StockMovement::getProductId).distinct().toList())
                .stream().collect(Collectors.toMap(Product::getId, Function.identity()));
        return PageResponse.of(result, m -> MovementDto.from(m, map.get(m.getProductId())));
    }
}
