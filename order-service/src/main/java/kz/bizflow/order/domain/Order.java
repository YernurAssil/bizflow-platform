package kz.bizflow.order.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import kz.bizflow.common.jpa.BaseEntity;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
public class Order extends BaseEntity {

    public enum PaymentStatus { UNPAID, PARTIALLY_PAID, PAID }

    public enum Channel { OFFICE, PHONE, WEBSITE, MARKETPLACE }

    @Column(nullable = false, unique = true)
    private String number;

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "client_name", nullable = false)
    private String clientName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status = OrderStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false)
    private PaymentStatus paymentStatus = PaymentStatus.UNPAID;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Channel channel = Channel.OFFICE;

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(precision = 15, scale = 2)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(name = "discount_total", precision = 15, scale = 2)
    private BigDecimal discountTotal = BigDecimal.ZERO;

    @Column(name = "vat_rate", precision = 5, scale = 2)
    private BigDecimal vatRate;

    @Column(name = "vat_total", precision = 15, scale = 2)
    private BigDecimal vatTotal = BigDecimal.ZERO;

    @Column(precision = 15, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @Column(name = "cost_total", precision = 15, scale = 2)
    private BigDecimal costTotal = BigDecimal.ZERO;

    private String comment;

    @Column(name = "external_ref")
    private String externalRef;

    @Column(name = "approved_by")
    private String approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "shipped_at")
    private Instant shippedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "cancel_reason")
    private String cancelReason;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "order_id", nullable = false)
    @OrderBy("id")
    private List<OrderItem> items = new ArrayList<>();

    /**
     * Пересчёт итогов. Цены включают НДС, поэтому НДС выделяется из суммы:
     * НДС = сумма × ставка / (100 + ставка).
     */
    public void recalculate() {
        BigDecimal sub = BigDecimal.ZERO;
        BigDecimal disc = BigDecimal.ZERO;
        BigDecimal vat = BigDecimal.ZERO;
        BigDecimal tot = BigDecimal.ZERO;
        BigDecimal cost = BigDecimal.ZERO;
        for (OrderItem i : items) {
            i.recalculate(vatRate);
            BigDecimal gross = i.getPrice().multiply(i.getQuantity()).setScale(2, RoundingMode.HALF_UP);
            sub = sub.add(gross);
            disc = disc.add(gross.subtract(i.getLineTotal()));
            vat = vat.add(i.getVatAmount());
            tot = tot.add(i.getLineTotal());
            cost = cost.add(i.getCostPrice().multiply(i.getQuantity()).setScale(2, RoundingMode.HALF_UP));
        }
        subtotal = sub;
        discountTotal = disc;
        vatTotal = vat;
        total = tot;
        costTotal = cost;
    }

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }
    public String getClientName() { return clientName; }
    public void setClientName(String clientName) { this.clientName = clientName; }
    public OrderStatus getStatus() { return status; }
    public void setStatus(OrderStatus status) { this.status = status; }
    public PaymentStatus getPaymentStatus() { return paymentStatus; }
    public void setPaymentStatus(PaymentStatus paymentStatus) { this.paymentStatus = paymentStatus; }
    public Channel getChannel() { return channel; }
    public void setChannel(Channel channel) { this.channel = channel; }
    public Long getWarehouseId() { return warehouseId; }
    public void setWarehouseId(Long warehouseId) { this.warehouseId = warehouseId; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getDiscountTotal() { return discountTotal; }
    public BigDecimal getVatRate() { return vatRate; }
    public void setVatRate(BigDecimal vatRate) { this.vatRate = vatRate; }
    public BigDecimal getVatTotal() { return vatTotal; }
    public BigDecimal getTotal() { return total; }
    public BigDecimal getCostTotal() { return costTotal; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public String getExternalRef() { return externalRef; }
    public void setExternalRef(String externalRef) { this.externalRef = externalRef; }
    public String getApprovedBy() { return approvedBy; }
    public void setApprovedBy(String approvedBy) { this.approvedBy = approvedBy; }
    public Instant getApprovedAt() { return approvedAt; }
    public void setApprovedAt(Instant approvedAt) { this.approvedAt = approvedAt; }
    public Instant getConfirmedAt() { return confirmedAt; }
    public void setConfirmedAt(Instant confirmedAt) { this.confirmedAt = confirmedAt; }
    public Instant getShippedAt() { return shippedAt; }
    public void setShippedAt(Instant shippedAt) { this.shippedAt = shippedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public String getCancelReason() { return cancelReason; }
    public void setCancelReason(String cancelReason) { this.cancelReason = cancelReason; }
    public List<OrderItem> getItems() { return items; }
}
