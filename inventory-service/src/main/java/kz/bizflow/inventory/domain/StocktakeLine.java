package kz.bizflow.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "stocktake_lines")
public class StocktakeLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "expected_qty", nullable = false, precision = 14, scale = 3)
    private BigDecimal expectedQty;

    @Column(name = "actual_qty", precision = 14, scale = 3)
    private BigDecimal actualQty;

    protected StocktakeLine() {
    }

    public StocktakeLine(Long productId, BigDecimal expectedQty) {
        this.productId = productId;
        this.expectedQty = expectedQty;
    }

    /** Расхождение: факт − учёт (положительное — излишек, отрицательное — недостача). */
    public BigDecimal difference() {
        return actualQty == null ? BigDecimal.ZERO : actualQty.subtract(expectedQty);
    }

    public Long getId() { return id; }
    public Long getProductId() { return productId; }
    public BigDecimal getExpectedQty() { return expectedQty; }
    public BigDecimal getActualQty() { return actualQty; }
    public void setActualQty(BigDecimal actualQty) { this.actualQty = actualQty; }
}
