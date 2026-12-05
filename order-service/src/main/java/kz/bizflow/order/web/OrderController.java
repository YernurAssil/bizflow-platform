package kz.bizflow.order.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.bizflow.common.web.PageResponse;
import kz.bizflow.order.domain.Order;
import kz.bizflow.order.domain.OrderStatus;
import kz.bizflow.order.service.InvoiceService;
import kz.bizflow.order.service.OrderService;
import kz.bizflow.order.web.OrderDtos.CancelRequest;
import kz.bizflow.order.web.OrderDtos.HistoryDto;
import kz.bizflow.order.web.OrderDtos.InvoiceDto;
import kz.bizflow.order.web.OrderDtos.OrderDto;
import kz.bizflow.order.web.OrderDtos.OrderListDto;
import kz.bizflow.order.web.OrderDtos.OrderRequest;
import kz.bizflow.order.web.OrderDtos.PaymentRequest;
import kz.bizflow.order.web.OrderDtos.StatusRequest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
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

@RestController
@Tag(name = "Заказы, счета и оплаты")
public class OrderController {

    private final OrderService orders;
    private final InvoiceService invoices;

    public OrderController(OrderService orders, InvoiceService invoices) {
        this.orders = orders;
        this.invoices = invoices;
    }

    @GetMapping("/api/orders")
    @PreAuthorize("hasAuthority('ORDER_READ')")
    public PageResponse<OrderListDto> list(@RequestParam(required = false) String q,
                                           @RequestParam(required = false) OrderStatus status,
                                           @RequestParam(required = false) Order.PaymentStatus paymentStatus,
                                           @RequestParam(required = false) Long clientId,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        return orders.search(q, status, paymentStatus, clientId, from, to,
                PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @GetMapping("/api/orders/{id}")
    @PreAuthorize("hasAuthority('ORDER_READ')")
    public OrderDto get(@PathVariable Long id) {
        return orders.get(id);
    }

    @GetMapping("/api/orders/{id}/history")
    @PreAuthorize("hasAuthority('ORDER_READ')")
    public List<HistoryDto> history(@PathVariable Long id) {
        return orders.history(id);
    }

    @Operation(summary = "Создать заказ (статус DRAFT)")
    @PostMapping("/api/orders")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ORDER_WRITE')")
    public OrderDto create(@Valid @RequestBody OrderRequest req) {
        return orders.create(req);
    }

    @PutMapping("/api/orders/{id}")
    @PreAuthorize("hasAuthority('ORDER_WRITE')")
    public OrderDto update(@PathVariable Long id, @Valid @RequestBody OrderRequest req) {
        return orders.update(id, req);
    }

    /**
     * Смена статуса. Подтверждение заказа, ожидающего согласования, требует права ORDER_APPROVE —
     * так реализуется разделение обязанностей (оформляет сотрудник, согласует менеджер).
     */
    @Operation(summary = "Смена статуса заказа по правилам жизненного цикла")
    @PostMapping("/api/orders/{id}/status")
    @PreAuthorize("hasAuthority('ORDER_WRITE')")
    public OrderDto changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest req, Authentication auth) {
        OrderDto current = orders.get(id);
        boolean approving = current.status() == OrderStatus.PENDING_APPROVAL
                && (req.status() == OrderStatus.CONFIRMED || req.status() == OrderStatus.CANCELLED);
        if (approving && auth.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals("ORDER_APPROVE"))) {
            throw new AccessDeniedException("Требуется право согласования заказов");
        }
        return orders.changeStatus(id, req.status(), req.comment());
    }

    @PostMapping("/api/orders/{id}/cancel")
    @PreAuthorize("hasAuthority('ORDER_WRITE')")
    public OrderDto cancel(@PathVariable Long id, @Valid @RequestBody CancelRequest req) {
        return orders.changeStatus(id, OrderStatus.CANCELLED, req.reason());
    }

    @Operation(summary = "Выставить счёт по заказу")
    @PostMapping("/api/orders/{id}/invoice")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ORDER_WRITE') or hasAuthority('PAYMENT_WRITE')")
    public InvoiceDto issueInvoice(@PathVariable Long id) {
        return invoices.issue(id);
    }

    @GetMapping("/api/orders/{id}/invoice")
    @PreAuthorize("hasAuthority('ORDER_READ')")
    public InvoiceDto invoiceByOrder(@PathVariable Long id) {
        return invoices.byOrder(id);
    }

    @GetMapping("/api/invoices")
    @PreAuthorize("hasAuthority('ORDER_READ')")
    public List<InvoiceDto> invoices() {
        return invoices.list();
    }

    @GetMapping("/api/invoices/{id}")
    @PreAuthorize("hasAuthority('ORDER_READ')")
    public InvoiceDto invoice(@PathVariable Long id) {
        return invoices.get(id);
    }

    @Operation(summary = "Зарегистрировать оплату по счёту (частичную или полную)")
    @PostMapping("/api/invoices/{id}/payments")
    @PreAuthorize("hasAuthority('PAYMENT_WRITE')")
    public InvoiceDto pay(@PathVariable Long id, @Valid @RequestBody PaymentRequest req) {
        return invoices.pay(id, req);
    }
}
