package kz.bizflow.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import kz.bizflow.common.security.CurrentUser;

import java.math.BigDecimal;
import java.time.Instant;

/** Неизменяемая запись журнала движения товара (приход, расход, перемещение, корректировка). */
@Entity
@Table(name = "stock_movements")
public class StockMovement {

    public enum Type { RECEIPT, ISSUE, TRANSFER, ADJUSTMENT, SALE, RETURN, WRITE_OFF }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Type type;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "warehouse_from_id")
    private Long warehouseFromId;

    @Column(name = "warehouse_to_id")
    private Long warehouseToId;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Column(name = "unit_cost", precision = 15, scale = 2)
    private BigDecimal unitCost;

    @Column(name = "document_ref")
    private String documentRef;

    private String comment;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "created_by")
    private String createdBy = CurrentUser.username();

    protected StockMovement() {
    }

    public StockMovement(Type type, Long productId, Long from, Long to, BigDecimal quantity, BigDecimal unitCost,
                         String documentRef, String comment) {
        this.type = type;
        this.productId = productId;
        this.warehouseFromId = from;
        this.warehouseToId = to;
        this.quantity = quantity;
        this.unitCost = unitCost;
        this.documentRef = documentRef;
        this.comment = comment;
    }

    public Long getId() { return id; }
    public Type getType() { return type; }
    public Long getProductId() { return productId; }
    public Long getWarehouseFromId() { return warehouseFromId; }
    public Long getWarehouseToId() { return warehouseToId; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getUnitCost() { return unitCost; }
    public String getDocumentRef() { return documentRef; }
    public String getComment() { return comment; }
    public Instant getCreatedAt() { return createdAt; }
    public String getCreatedBy() { return createdBy; }
}
