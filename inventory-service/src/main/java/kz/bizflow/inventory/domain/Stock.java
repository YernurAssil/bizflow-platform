package kz.bizflow.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import kz.bizflow.common.jpa.BaseEntity;

import java.math.BigDecimal;

/** Остаток товара на складе. reserved — количество, зарезервированное под подтверждённые заказы. */
@Entity
@Table(name = "stock")
public class Stock extends BaseEntity {

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal reserved = BigDecimal.ZERO;

    protected Stock() {
    }

    public Stock(Long productId, Long warehouseId) {
        this.productId = productId;
        this.warehouseId = warehouseId;
    }

    /** Доступно к продаже = остаток − резерв. */
    public BigDecimal available() {
        return quantity.subtract(reserved);
    }

    public Long getProductId() { return productId; }
    public Long getWarehouseId() { return warehouseId; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public BigDecimal getReserved() { return reserved; }
    public void setReserved(BigDecimal reserved) { this.reserved = reserved; }
}
