package kz.bizflow.order.service;

import kz.bizflow.common.events.EventPublisher;
import kz.bizflow.common.events.EventTypes;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.order.domain.Invoice;
import kz.bizflow.order.domain.Order;
import kz.bizflow.order.domain.OrderStatus;
import kz.bizflow.order.domain.Payment;
import kz.bizflow.order.repository.InvoiceRepository;
import kz.bizflow.order.repository.OrderRepository;
import kz.bizflow.order.repository.PaymentRepository;
import kz.bizflow.order.web.OrderDtos.InvoiceDto;
import kz.bizflow.order.web.OrderDtos.PaymentDto;
import kz.bizflow.order.web.OrderDtos.PaymentRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Счета на оплату и регистрация платежей (частичных и полных). */
@Service
public class InvoiceService {

    private final InvoiceRepository invoices;
    private final PaymentRepository payments;
    private final OrderRepository orders;
    private final OrderService orderService;
    private final EventPublisher events;
    private final int dueDays;

    public InvoiceService(InvoiceRepository invoices, PaymentRepository payments, OrderRepository orders,
                          OrderService orderService, EventPublisher events,
                          @Value("${bizflow.invoice-due-days:10}") int dueDays) {
        this.invoices = invoices;
        this.payments = payments;
        this.orders = orders;
        this.orderService = orderService;
        this.events = events;
        this.dueDays = dueDays;
    }

    @Transactional(readOnly = true)
    public List<InvoiceDto> list() {
        List<Invoice> all = invoices.findAllByOrderByIssueDateDescIdDesc();
        Map<Long, String> numbers = orders.findAllById(all.stream().map(Invoice::getOrderId).toList()).stream()
                .collect(Collectors.toMap(Order::getId, Order::getNumber));
        return all.stream().map(i -> InvoiceDto.from(i, numbers.get(i.getOrderId()), List.of())).toList();
    }

    @Transactional(readOnly = true)
    public InvoiceDto get(Long id) {
        Invoice i = find(id);
        return toDto(i);
    }

    @Transactional(readOnly = true)
    public InvoiceDto byOrder(Long orderId) {
        return invoices.findByOrderId(orderId).map(this::toDto)
                .orElseThrow(() -> ApiException.notFound("Счёт по заказу", orderId));
    }

    /** Выставление счёта: заказ должен быть подтверждён (или отгружен — для постоплаты). */
    @Transactional
    public InvoiceDto issue(Long orderId) {
        Order o = orderService.find(orderId);
        if (o.getStatus() != OrderStatus.CONFIRMED && o.getStatus() != OrderStatus.SHIPPED) {
            throw ApiException.business("ORDER_NOT_CONFIRMED", "Счёт выставляется по подтверждённому заказу");
        }
        if (invoices.findByOrderId(orderId).isPresent()) {
            throw ApiException.conflict("INVOICE_EXISTS", "Счёт по заказу уже выставлен");
        }
        Invoice inv = new Invoice();
        inv.setNumber("INV-" + Year.now() + "-" + String.format("%06d", invoices.nextNumber()));
        inv.setOrderId(o.getId());
        inv.setClientId(o.getClientId());
        inv.setClientName(o.getClientName());
        inv.setAmount(o.getTotal());
        inv.setVatAmount(o.getVatTotal());
        inv.setIssueDate(LocalDate.now());
        inv.setDueDate(LocalDate.now().plusDays(dueDays));
        Invoice saved = invoices.save(inv);

        Map<String, Object> payload = OrderService.payload(o);
        payload.put("invoiceId", saved.getId());
        payload.put("invoiceNumber", saved.getNumber());
        payload.put("amount", saved.getAmount());
        payload.put("dueDate", saved.getDueDate().toString());
        events.publish(EventTypes.INVOICE_ISSUED, payload);
        return toDto(saved);
    }

    @Transactional
    public InvoiceDto pay(Long invoiceId, PaymentRequest req) {
        Invoice inv = find(invoiceId);
        if (inv.getStatus() == Invoice.Status.PAID || inv.getStatus() == Invoice.Status.CANCELLED) {
            throw ApiException.business("INVOICE_CLOSED", "Счёт уже оплачен или аннулирован");
        }
        if (req.amount().compareTo(inv.outstanding()) > 0) {
            throw ApiException.business("OVERPAYMENT", "Сумма платежа превышает остаток к оплате: " + inv.outstanding());
        }
        Payment p = new Payment();
        p.setInvoiceId(inv.getId());
        p.setAmount(req.amount());
        p.setMethod(req.method());
        p.setPaidAt(req.paidAt() != null ? req.paidAt() : Instant.now());
        p.setReference(req.reference());
        payments.save(p);

        inv.setPaidAmount(inv.getPaidAmount().add(req.amount()));
        boolean full = inv.outstanding().signum() == 0;
        inv.setStatus(full ? Invoice.Status.PAID : Invoice.Status.PARTIALLY_PAID);
        if (full) {
            orderService.onFullyPaid(inv.getOrderId());
        } else {
            orderService.onPartiallyPaid(inv.getOrderId());
        }

        Order o = orderService.find(inv.getOrderId());
        Map<String, Object> payload = OrderService.payload(o);
        payload.put("invoiceId", inv.getId());
        payload.put("invoiceNumber", inv.getNumber());
        payload.put("amount", req.amount());
        payload.put("method", req.method().name());
        payload.put("fullyPaid", full);
        payload.put("items", o.getItems().stream().map(i -> Map.of(
                "name", i.getName(), "quantity", i.getQuantity(), "price", i.getPrice(),
                "total", i.getLineTotal())).toList());
        events.publish(EventTypes.PAYMENT_RECEIVED, payload);
        return toDto(inv);
    }

    private Invoice find(Long id) {
        return invoices.findById(id).orElseThrow(() -> ApiException.notFound("Счёт", id));
    }

    private InvoiceDto toDto(Invoice i) {
        String orderNumber = orders.findById(i.getOrderId()).map(Order::getNumber).orElse(null);
        List<PaymentDto> list = payments.findByInvoiceIdOrderByPaidAtAsc(i.getId()).stream().map(PaymentDto::from).toList();
        return InvoiceDto.from(i, orderNumber, list);
    }
}
