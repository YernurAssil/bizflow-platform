package kz.bizflow.procurement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/** Общие поля строк документов закупки. */
@MappedSuperclass
public abstract class PurchaseItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false)
    private String sku;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String unit;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    public Long getId() { return id; }
    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }
    public String getSku() { return sku; }
    public void setSku(String sku) { this.sku = sku; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }

    /** Строка заявки на закупку. */
    @Entity
    @Table(name = "purchase_request_items")
    public static class RequestItem extends PurchaseItem {

        @Column(name = "estimated_price", precision = 15, scale = 2)
        private BigDecimal estimatedPrice = BigDecimal.ZERO;

        public BigDecimal getEstimatedPrice() { return estimatedPrice; }
        public void setEstimatedPrice(BigDecimal estimatedPrice) { this.estimatedPrice = estimatedPrice; }
    }

    /** Строка заказа поставщику. */
    @Entity
    @Table(name = "purchase_order_items")
    public static class OrderItem extends PurchaseItem {

        @Column(name = "received_quantity", precision = 14, scale = 3)
        private BigDecimal receivedQuantity = BigDecimal.ZERO;

        @Column(nullable = false, precision = 15, scale = 2)
        private BigDecimal price;

        public BigDecimal remaining() {
            return getQuantity().subtract(receivedQuantity);
        }

        public BigDecimal getReceivedQuantity() { return receivedQuantity; }
        public void setReceivedQuantity(BigDecimal receivedQuantity) { this.receivedQuantity = receivedQuantity; }
        public BigDecimal getPrice() { return price; }
        public void setPrice(BigDecimal price) { this.price = price; }
    }
}
