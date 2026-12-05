package kz.bizflow.inventory.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.bizflow.inventory.service.CatalogService;
import kz.bizflow.inventory.service.StockService;
import kz.bizflow.inventory.web.InventoryDtos.ProductInfo;
import kz.bizflow.inventory.web.InventoryDtos.StockOperationRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Внутренний API для межсервисного взаимодействия (order-service, procurement-service).
 * Доступен только с сервисным токеном (роль SYSTEM); не публикуется через API Gateway.
 */
@RestController
@RequestMapping("/internal")
@PreAuthorize("hasRole('SYSTEM')")
@Tag(name = "Внутренний API склада")
public class InternalStockController {

    private final StockService stockService;
    private final CatalogService catalog;

    public InternalStockController(StockService stockService, CatalogService catalog) {
        this.stockService = stockService;
        this.catalog = catalog;
    }

    @Operation(summary = "Сведения о товарах (цены, доступный остаток)")
    @PostMapping("/products/batch")
    public List<ProductInfo> products(@RequestBody List<Long> ids) {
        return catalog.info(ids);
    }

    @Operation(summary = "Поиск товаров по артикулам (импорт заказов из внешних систем)")
    @PostMapping("/products/by-sku")
    public List<ProductInfo> productsBySku(@RequestBody List<String> skus) {
        return catalog.infoBySku(skus);
    }

    @Operation(summary = "Резервирование под заказ (всё или ничего)")
    @PostMapping("/stock/reserve")
    public ResponseEntity<Void> reserve(@Valid @RequestBody StockOperationRequest req) {
        stockService.reserve(req);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/stock/release")
    public ResponseEntity<Void> release(@Valid @RequestBody StockOperationRequest req) {
        stockService.release(req);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Отгрузка: списание зарезервированного товара (идемпотентно)")
    @PostMapping("/stock/ship")
    public ResponseEntity<Void> ship(@Valid @RequestBody StockOperationRequest req) {
        stockService.ship(req);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Поступление по документу закупки")
    @PostMapping("/stock/receive")
    public ResponseEntity<Void> receive(@Valid @RequestBody StockOperationRequest req) {
        stockService.receiveDocument(req);
        return ResponseEntity.noContent().build();
    }
}
