package kz.bizflow.inventory.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kz.bizflow.inventory.domain.Product;
import kz.bizflow.inventory.domain.StockMovement;
import kz.bizflow.inventory.domain.Warehouse;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class InventoryDtos {

    private InventoryDtos() {
    }

    public record ProductRequest(@NotBlank @Size(max = 50) String sku,
                                 @NotBlank @Size(max = 200) String name,
                                 Long categoryId,
                                 @NotBlank @Size(max = 20) String unit,
                                 @Size(max = 50) String barcode,
                                 @NotNull @DecimalMin("0") BigDecimal purchasePrice,
                                 @NotNull @DecimalMin("0") BigDecimal salePrice,
                                 @NotNull @DecimalMin("0") BigDecimal minStock,
                                 Boolean active,
                                 @Size(max = 2000) String description) {
    }

    public record ProductDto(Long id, String sku, String name, Long categoryId, String categoryName, String unit,
                             String barcode, BigDecimal purchasePrice, BigDecimal salePrice, BigDecimal minStock,
                             BigDecimal totalQuantity, BigDecimal available, boolean lowStock, boolean active,
                             String description) {
        public static ProductDto from(Product p, String categoryName, BigDecimal total, BigDecimal available) {
            return new ProductDto(p.getId(), p.getSku(), p.getName(), p.getCategoryId(), categoryName, p.getUnit(),
                    p.getBarcode(), p.getPurchasePrice(), p.getSalePrice(), p.getMinStock(), total, available,
                    total.compareTo(p.getMinStock()) <= 0, p.isActive(), p.getDescription());
        }
    }

    /** Данные о товаре для других сервисов (заказы, закупки). */
    public record ProductInfo(Long id, String sku, String name, String unit, BigDecimal salePrice,
                              BigDecimal purchasePrice, BigDecimal available, boolean active) {
    }

    public record CategoryRequest(@NotBlank @Size(max = 100) String name, Long parentId) {
    }

    public record WarehouseRequest(@NotBlank @Size(max = 20) String code, @NotBlank @Size(max = 100) String name,
                                   @Size(max = 300) String address, Boolean active) {
    }

    public record WarehouseDto(Long id, String code, String name, String address, boolean active) {
        public static WarehouseDto from(Warehouse w) {
            return new WarehouseDto(w.getId(), w.getCode(), w.getName(), w.getAddress(), w.isActive());
        }
    }

    public record StockDto(Long productId, String sku, String productName, String unit, Long warehouseId,
                           String warehouseName, BigDecimal quantity, BigDecimal reserved, BigDecimal available,
                           BigDecimal minStock, BigDecimal stockValue) {
    }

    /** Ручная складская операция. */
    public record MovementRequest(@NotNull StockMovement.Type type,
                                  @NotNull Long productId,
                                  Long warehouseFromId,
                                  Long warehouseToId,
                                  @NotNull @DecimalMin(value = "0.001") BigDecimal quantity,
                                  @DecimalMin("0") BigDecimal unitCost,
                                  @Size(max = 50) String documentRef,
                                  @Size(max = 300) String comment) {
    }

    public record MovementDto(Long id, StockMovement.Type type, Long productId, String sku, String productName,
                              Long warehouseFromId, Long warehouseToId, BigDecimal quantity, BigDecimal unitCost,
                              String documentRef, String comment, Instant createdAt, String createdBy) {
        public static MovementDto from(StockMovement m, Product p) {
            return new MovementDto(m.getId(), m.getType(), m.getProductId(), p == null ? null : p.getSku(),
                    p == null ? null : p.getName(), m.getWarehouseFromId(), m.getWarehouseToId(), m.getQuantity(),
                    m.getUnitCost(), m.getDocumentRef(), m.getComment(), m.getCreatedAt(), m.getCreatedBy());
        }
    }

    // ---- внутренний API складских операций по документам ----

    public record StockLine(@NotNull Long productId, @NotNull @DecimalMin("0.001") BigDecimal quantity,
                            BigDecimal unitCost) {
    }

    public record StockOperationRequest(@NotBlank String documentRef, @NotNull Long warehouseId,
                                        @NotEmpty List<@Valid StockLine> lines) {
    }

    public record ShortageDto(Long productId, String sku, String name, BigDecimal requested, BigDecimal available) {
    }

    // ---- инвентаризация ----

    public record StocktakeCreateRequest(@NotNull Long warehouseId, @Size(max = 300) String comment) {
    }

    public record StocktakeCountRequest(@NotEmpty List<@Valid CountLine> lines) {
        public record CountLine(@NotNull Long lineId, @NotNull @DecimalMin("0") BigDecimal actualQty) {
        }
    }

    public record StocktakeLineDto(Long id, Long productId, String sku, String name, String unit,
                                   BigDecimal expectedQty, BigDecimal actualQty, BigDecimal difference) {
    }

    public record StocktakeDto(Long id, String number, Long warehouseId, String warehouseName, String status,
                               String comment, Instant createdAt, String createdBy, Instant completedAt,
                               List<StocktakeLineDto> lines) {
    }
}
