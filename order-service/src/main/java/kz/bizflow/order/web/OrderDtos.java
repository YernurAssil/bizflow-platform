package kz.bizflow.order.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kz.bizflow.order.domain.Invoice;
import kz.bizflow.order.domain.Order;
import kz.bizflow.order.domain.OrderItem;
import kz.bizflow.order.domain.OrderStatus;
import kz.bizflow.order.domain.OrderStatusHistory;
import kz.bizflow.order.domain.Payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record ItemRequest(@NotNull Long productId,
                              @NotNull @DecimalMin("0.001") BigDecimal quantity,
                              @DecimalMin("0") BigDecimal price,
                              @DecimalMin("0") @DecimalMax("100") BigDecimal discountPercent) {
    }

    public record OrderRequest(@NotNull Long clientId,
                               Long warehouseId,
                               Order.Channel channel,
                               @Size(max = 1000) String comment,
                               @Size(max = 100) String externalRef,
                               @NotEmpty List<@Valid ItemRequest> items) {
    }

    public record StatusRequest(@NotNull OrderStatus status, @Size(max = 300) String comment) {
    }

    public record CancelRequest(@Size(max = 300) String reason) {
    }

    public record ItemDto(Long id, Long productId, String sku, String name, String unit, BigDecimal quantity,
                          BigDecimal price, BigDecimal discountPercent, BigDecimal lineTotal, BigDecimal vatAmount) {
        static ItemDto from(OrderItem i) {
            return new ItemDto(i.getId(), i.getProductId(), i.getSku(), i.getName(), i.getUnit(), i.getQuantity(),
                    i.getPrice(), i.getDiscountPercent(), i.getLineTotal(), i.getVatAmount());
        }
    }

    public record HistoryDto(OrderStatus fromStatus, OrderStatus toStatus, String comment, Instant changedAt,
                             String changedBy) {
        public static HistoryDto from(OrderStatusHistory h) {
            return new HistoryDto(h.getFromStatus(), h.getToStatus(), h.getComment(), h.getChangedAt(), h.getChangedBy());
        }
    }

    public record OrderDto(Long id, String number, Long clientId, String clientName, OrderStatus status,
                           Order.PaymentStatus paymentStatus, Order.Channel channel, Long warehouseId,
                           BigDecimal subtotal, BigDecimal discountTotal, BigDecimal vatRate, BigDecimal vatTotal,
                           BigDecimal total, String comment, String externalRef, String approvedBy,
                           Instant createdAt, String createdBy, Instant shippedAt, String cancelReason,
                           List<OrderStatus> allowedTransitions, List<ItemDto> items, Long version) {
        public static OrderDto from(Order o) {
            return new OrderDto(o.getId(), o.getNumber(), o.getClientId(), o.getClientName(), o.getStatus(),
                    o.getPaymentStatus(), o.getChannel(), o.getWarehouseId(), o.getSubtotal(), o.getDiscountTotal(),
                    o.getVatRate(), o.getVatTotal(), o.getTotal(), o.getComment(), o.getExternalRef(),
                    o.getApprovedBy(), o.getCreatedAt(), o.getCreatedBy(), o.getShippedAt(), o.getCancelReason(),
                    o.getStatus().allowedTargets().stream().sorted().toList(),
                    o.getItems().stream().map(ItemDto::from).toList(), o.getVersion());
        }
    }

    public record OrderListDto(Long id, String number, String clientName, OrderStatus status,
                               Order.PaymentStatus paymentStatus, Order.Channel channel, BigDecimal total,
                               int itemsCount, Instant createdAt, String createdBy) {
        public static OrderListDto from(Order o) {
            return new OrderListDto(o.getId(), o.getNumber(), o.getClientName(), o.getStatus(), o.getPaymentStatus(),
                    o.getChannel(), o.getTotal(), o.getItems().size(), o.getCreatedAt(), o.getCreatedBy());
        }
    }

    public record PaymentRequest(@NotNull @DecimalMin("0.01") BigDecimal amount,
                                 @NotNull Payment.Method method,
                                 Instant paidAt,
                                 @Size(max = 100) String reference) {
    }

    public record PaymentDto(Long id, BigDecimal amount, Payment.Method method, Instant paidAt, String reference,
                             String createdBy) {
        public static PaymentDto from(Payment p) {
            return new PaymentDto(p.getId(), p.getAmount(), p.getMethod(), p.getPaidAt(), p.getReference(),
                    p.getCreatedBy());
        }
    }

    public record InvoiceDto(Long id, String number, Long orderId, String orderNumber, Long clientId, String clientName,
                             BigDecimal amount, BigDecimal vatAmount, BigDecimal paidAmount, BigDecimal outstanding,
                             Invoice.Status status, LocalDate issueDate, LocalDate dueDate, boolean overdue,
                             List<PaymentDto> payments) {
        public static InvoiceDto from(Invoice i, String orderNumber, List<PaymentDto> payments) {
            return new InvoiceDto(i.getId(), i.getNumber(), i.getOrderId(), orderNumber, i.getClientId(),
                    i.getClientName(), i.getAmount(), i.getVatAmount(), i.getPaidAmount(), i.outstanding(),
                    i.getStatus(), i.getIssueDate(), i.getDueDate(), i.isOverdue(), payments);
        }
    }
}
