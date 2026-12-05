package kz.bizflow.common.events;

import java.util.List;

/** Каталог типов доменных событий (используется и как триггеры конструктора бизнес-процессов). */
public final class EventTypes {

    public static final String EXCHANGE = "bizflow.events";
    public static final String COMMANDS_EXCHANGE = "bizflow.commands";
    public static final String DLX = "bizflow.dlx";

    // CRM
    public static final String CLIENT_CREATED = "client.created";
    public static final String DEAL_STAGE_CHANGED = "deal.stage_changed";
    // Заказы
    public static final String ORDER_CREATED = "order.created";
    public static final String ORDER_STATUS_CHANGED = "order.status_changed";
    public static final String ORDER_SHIPPED = "order.shipped";
    public static final String ORDER_CANCELLED = "order.cancelled";
    public static final String INVOICE_ISSUED = "invoice.issued";
    public static final String PAYMENT_RECEIVED = "payment.received";
    // Склад
    public static final String STOCK_LOW = "stock.low";
    public static final String STOCK_MOVED = "stock.moved";
    // Закупки
    public static final String PURCHASE_REQUEST_SUBMITTED = "purchase_request.submitted";
    public static final String PURCHASE_ORDER_RECEIVED = "purchase_order.received";
    // Интеграции
    public static final String MARKETPLACE_ORDER_IMPORTED = "marketplace.order_imported";

    // Команды
    public static final String CMD_SEND_NOTIFICATION = "notification.send";

    public static final List<String> TRIGGERS = List.of(
            CLIENT_CREATED, DEAL_STAGE_CHANGED, ORDER_CREATED, ORDER_STATUS_CHANGED, ORDER_SHIPPED,
            ORDER_CANCELLED, INVOICE_ISSUED, PAYMENT_RECEIVED, STOCK_LOW, PURCHASE_REQUEST_SUBMITTED,
            PURCHASE_ORDER_RECEIVED, MARKETPLACE_ORDER_IMPORTED);

    private EventTypes() {
    }
}
