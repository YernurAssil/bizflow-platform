package kz.bizflow.order.service;

import kz.bizflow.common.events.EventPublisher;
import kz.bizflow.common.events.EventTypes;
import kz.bizflow.common.security.CurrentUser;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.common.web.PageResponse;
import kz.bizflow.order.client.RemoteClients.ClientBrief;
import kz.bizflow.order.client.RemoteClients.CrmClient;
import kz.bizflow.order.client.RemoteClients.InventoryClient;
import kz.bizflow.order.client.RemoteClients.ProductInfo;
import kz.bizflow.order.client.RemoteClients.StockLine;
import kz.bizflow.order.client.RemoteClients.StockOperation;
import kz.bizflow.order.domain.Order;
import kz.bizflow.order.domain.OrderItem;
import kz.bizflow.order.domain.OrderStatus;
import kz.bizflow.order.domain.OrderStatusHistory;
import kz.bizflow.order.repository.OrderRepository;
import kz.bizflow.order.repository.OrderStatusHistoryRepository;
import kz.bizflow.order.web.OrderDtos.HistoryDto;
import kz.bizflow.order.web.OrderDtos.ItemRequest;
import kz.bizflow.order.web.OrderDtos.OrderDto;
import kz.bizflow.order.web.OrderDtos.OrderListDto;
import kz.bizflow.order.web.OrderDtos.OrderRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.Year;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Управление заказами. Переходы статусов выполняются только по правилам конечного автомата
 * {@link OrderStatus}. Операции, затрагивающие склад, реализованы по паттерну «Сага» (оркестрация):
 * сначала выполняется удалённый шаг (резерв/отгрузка), затем локальная транзакция; при откате
 * локальной транзакции выполняется компенсирующее действие (снятие резерва).
 */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orders;
    private final OrderStatusHistoryRepository history;
    private final InventoryClient inventory;
    private final CrmClient crm;
    private final EventPublisher events;
    private final BigDecimal vatRate;
    private final Long defaultWarehouseId;

    public OrderService(OrderRepository orders, OrderStatusHistoryRepository history, InventoryClient inventory,
                        CrmClient crm, EventPublisher events,
                        @Value("${bizflow.vat-rate:16}") BigDecimal vatRate,
                        @Value("${bizflow.default-warehouse-id:1}") Long defaultWarehouseId) {
        this.orders = orders;
        this.history = history;
        this.inventory = inventory;
        this.crm = crm;
        this.events = events;
        this.vatRate = vatRate;
        this.defaultWarehouseId = defaultWarehouseId;
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderListDto> search(String q, OrderStatus status, Order.PaymentStatus paymentStatus,
                                             Long clientId, Instant from, Instant to, Pageable pageable) {
        return PageResponse.of(orders.findAll(OrderRepository.filter(q, status, paymentStatus, clientId, from, to),
                pageable), OrderListDto::from);
    }

    @Transactional(readOnly = true)
    public OrderDto get(Long id) {
        return OrderDto.from(find(id));
    }

    @Transactional(readOnly = true)
    public List<HistoryDto> history(Long id) {
        return history.findByOrderIdOrderByChangedAtAsc(id).stream().map(HistoryDto::from).toList();
    }

    /** Создание заказа в статусе DRAFT. Цены и себестоимость подтягиваются из складского сервиса. */
    @Transactional
    public OrderDto create(OrderRequest req) {
        if (req.externalRef() != null && req.channel() != null
                && orders.findByChannelAndExternalRef(req.channel(), req.externalRef()).isPresent()) {
            throw ApiException.conflict("DUPLICATE_EXTERNAL_ORDER", "Заказ " + req.externalRef() + " уже импортирован");
        }
        ClientBrief client = crm.client(req.clientId());
        Order o = new Order();
        o.setNumber("ORD-" + Year.now() + "-" + String.format("%06d", orders.nextNumber()));
        o.setClientId(client.id());
        o.setClientName(client.name());
        o.setChannel(req.channel() != null ? req.channel() : Order.Channel.OFFICE);
        o.setWarehouseId(req.warehouseId() != null ? req.warehouseId() : defaultWarehouseId);
        o.setComment(req.comment());
        o.setExternalRef(req.externalRef());
        o.setVatRate(vatRate);
        fillItems(o, req.items());
        Order saved = orders.save(o);
        history.save(new OrderStatusHistory(saved.getId(), null, OrderStatus.DRAFT, "Создан"));

        Map<String, Object> payload = payload(saved);
        payload.put("clientSegment", client.segment());
        payload.put("clientEmail", client.email());
        events.publish(EventTypes.ORDER_CREATED, payload);
        return OrderDto.from(saved);
    }

    /** Редактирование доступно только в статусе DRAFT. */
    @Transactional
    public OrderDto update(Long id, OrderRequest req) {
        Order o = find(id);
        if (!o.getStatus().isEditable()) {
            throw ApiException.business("ORDER_NOT_EDITABLE", "Редактировать можно только черновик заказа");
        }
        if (!o.getClientId().equals(req.clientId())) {
            ClientBrief client = crm.client(req.clientId());
            o.setClientId(client.id());
            o.setClientName(client.name());
        }
        if (req.warehouseId() != null) {
            o.setWarehouseId(req.warehouseId());
        }
        o.setComment(req.comment());
        o.getItems().clear();
        fillItems(o, req.items());
        return OrderDto.from(o);
    }

    private void fillItems(Order o, List<ItemRequest> items) {
        Map<Long, ProductInfo> products = inventory.products(items.stream().map(ItemRequest::productId).distinct().toList())
                .stream().collect(Collectors.toMap(ProductInfo::id, Function.identity()));
        for (ItemRequest r : items) {
            ProductInfo p = products.get(r.productId());
            if (p == null || !p.active()) {
                throw ApiException.business("PRODUCT_UNAVAILABLE", "Товар id=" + r.productId() + " не найден или выведен из продажи");
            }
            OrderItem item = new OrderItem();
            item.setProductId(p.id());
            item.setSku(p.sku());
            item.setName(p.name());
            item.setUnit(p.unit());
            item.setQuantity(r.quantity());
            item.setPrice(r.price() != null ? r.price() : p.salePrice());
            item.setDiscountPercent(r.discountPercent() != null ? r.discountPercent() : BigDecimal.ZERO);
            item.setCostPrice(p.purchasePrice());
            o.getItems().add(item);
        }
        o.recalculate();
    }

    /**
     * Универсальная смена статуса (используется UI и движком бизнес-процессов).
     * Проверяет допустимость перехода и выполняет связанные действия.
     */
    @Transactional
    public OrderDto changeStatus(Long id, OrderStatus target, String comment) {
        Order o = find(id);
        OrderStatus from = o.getStatus();
        if (from == target) {
            return OrderDto.from(o);
        }
        if (!from.canMoveTo(target)) {
            throw ApiException.business("INVALID_TRANSITION",
                    String.format("Переход заказа %s из статуса %s в %s недопустим", o.getNumber(), from, target));
        }
        switch (target) {
            case CONFIRMED -> confirm(o, from);
            case SHIPPED -> ship(o);
            case CANCELLED -> cancel(o, from, comment);
            case COMPLETED -> {
                if (o.getPaymentStatus() != Order.PaymentStatus.PAID) {
                    throw ApiException.business("NOT_PAID", "Заказ нельзя завершить до полной оплаты");
                }
                o.setCompletedAt(Instant.now());
            }
            case PENDING_APPROVAL, DRAFT -> { /* только смена статуса */ }
        }
        applyStatus(o, from, target, comment);
        return OrderDto.from(o);
    }

    private void confirm(Order o, OrderStatus from) {
        if (from == OrderStatus.PENDING_APPROVAL) {
            o.setApprovedBy(CurrentUser.username());
            o.setApprovedAt(Instant.now());
        }
        StockOperation op = stockOperation(o);
        inventory.reserve(op);
        // компенсация: если локальная транзакция не зафиксируется, резерв будет снят
        afterRollback(() -> inventory.release(op), "снятие резерва по заказу " + o.getNumber());
        o.setConfirmedAt(Instant.now());
    }

    private void ship(Order o) {
        inventory.ship(stockOperation(o));
        o.setShippedAt(Instant.now());
    }

    private void cancel(Order o, OrderStatus from, String reason) {
        if (from.holdsReservation()) {
            inventory.release(stockOperation(o));
        }
        o.setCancelReason(reason);
        events.publish(EventTypes.ORDER_CANCELLED, payload(o));
    }

    /** Вызывается после полной оплаты: отгруженный и оплаченный заказ автоматически завершается. */
    @Transactional
    public void onFullyPaid(Long orderId) {
        Order o = find(orderId);
        o.setPaymentStatus(Order.PaymentStatus.PAID);
        if (o.getStatus() == OrderStatus.SHIPPED) {
            o.setCompletedAt(Instant.now());
            applyStatus(o, OrderStatus.SHIPPED, OrderStatus.COMPLETED, "Автоматически: заказ оплачен и отгружен");
        }
    }

    @Transactional
    public void onPartiallyPaid(Long orderId) {
        find(orderId).setPaymentStatus(Order.PaymentStatus.PARTIALLY_PAID);
    }

    private void applyStatus(Order o, OrderStatus from, OrderStatus to, String comment) {
        o.setStatus(to);
        history.save(new OrderStatusHistory(o.getId(), from, to, comment));
        if (to == OrderStatus.SHIPPED) {
            if (o.getPaymentStatus() == Order.PaymentStatus.PAID) {
                o.setCompletedAt(Instant.now());
                o.setStatus(OrderStatus.COMPLETED);
                history.save(new OrderStatusHistory(o.getId(), OrderStatus.SHIPPED, OrderStatus.COMPLETED,
                        "Автоматически: заказ оплачен и отгружен"));
            }
        }
        Map<String, Object> payload = payload(o);
        payload.put("fromStatus", from.name());
        payload.put("toStatus", o.getStatus().name());
        payload.put("comment", comment);
        events.publish(EventTypes.ORDER_STATUS_CHANGED, payload);
        if (to == OrderStatus.SHIPPED) {
            events.publish(EventTypes.ORDER_SHIPPED, payload(o));
        }
    }

    Order find(Long id) {
        return orders.findById(id).orElseThrow(() -> ApiException.notFound("Заказ", id));
    }

    private static StockOperation stockOperation(Order o) {
        return new StockOperation(o.getNumber(), o.getWarehouseId(), o.getItems().stream()
                .map(i -> new StockLine(i.getProductId(), i.getQuantity(), null)).toList());
    }

    /** Плоский набор данных заказа для событий (используется в условиях конструктора процессов). */
    static Map<String, Object> payload(Order o) {
        Map<String, Object> p = new HashMap<>();
        p.put("orderId", o.getId());
        p.put("orderNumber", o.getNumber());
        p.put("clientId", o.getClientId());
        p.put("clientName", o.getClientName());
        p.put("total", o.getTotal());
        p.put("status", o.getStatus().name());
        p.put("paymentStatus", o.getPaymentStatus().name());
        p.put("channel", o.getChannel().name());
        p.put("itemsCount", o.getItems().size());
        p.put("warehouseId", o.getWarehouseId());
        p.put("createdBy", o.getCreatedBy());
        return p;
    }

    private static void afterRollback(Runnable compensation, String description) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    try {
                        compensation.run();
                        log.warn("Выполнена компенсация: {}", description);
                    } catch (Exception e) {
                        log.error("Не удалось выполнить компенсацию ({}): {}", description, e.getMessage());
                    }
                }
            }
        });
    }
}
