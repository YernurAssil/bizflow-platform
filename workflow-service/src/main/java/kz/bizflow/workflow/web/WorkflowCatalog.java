package kz.bizflow.workflow.web;

import kz.bizflow.common.events.EventTypes;
import kz.bizflow.workflow.web.WorkflowDtos.CatalogDto;
import kz.bizflow.workflow.web.WorkflowDtos.Item;
import kz.bizflow.workflow.web.WorkflowDtos.TriggerInfo;

import java.util.List;

/**
 * Справочник конструктора: события-триггеры с доступными переменными, типы узлов, действия, операторы.
 * Используется фронтендом для построения палитры и подсказок — пользователь выбирает из списков, а не пишет код.
 */
final class WorkflowCatalog {

    private WorkflowCatalog() {
    }

    private static final List<String> ORDER_FIELDS = List.of("orderId", "orderNumber", "clientId", "clientName",
            "clientSegment", "clientEmail", "total", "status", "paymentStatus", "channel", "itemsCount", "warehouseId",
            "createdBy");

    static final CatalogDto CATALOG = new CatalogDto(
            List.of(
                    new TriggerInfo(EventTypes.ORDER_CREATED, "Создан заказ", ORDER_FIELDS),
                    new TriggerInfo(EventTypes.ORDER_STATUS_CHANGED, "Изменён статус заказа",
                            concat(ORDER_FIELDS, "fromStatus", "toStatus", "comment")),
                    new TriggerInfo(EventTypes.ORDER_SHIPPED, "Заказ отгружен", ORDER_FIELDS),
                    new TriggerInfo(EventTypes.ORDER_CANCELLED, "Заказ отменён", ORDER_FIELDS),
                    new TriggerInfo(EventTypes.INVOICE_ISSUED, "Выставлен счёт",
                            concat(ORDER_FIELDS, "invoiceId", "invoiceNumber", "amount", "dueDate")),
                    new TriggerInfo(EventTypes.PAYMENT_RECEIVED, "Поступила оплата",
                            concat(ORDER_FIELDS, "invoiceNumber", "amount", "method", "fullyPaid")),
                    new TriggerInfo(EventTypes.CLIENT_CREATED, "Новый клиент",
                            List.of("clientId", "clientName", "segment", "source", "email", "manager")),
                    new TriggerInfo(EventTypes.DEAL_STAGE_CHANGED, "Сделка перешла на этап",
                            List.of("dealId", "title", "clientId", "clientName", "amount", "fromStage", "toStage", "owner")),
                    new TriggerInfo(EventTypes.STOCK_LOW, "Остаток ниже минимального",
                            List.of("productId", "sku", "productName", "available", "minStock", "suggestedQuantity",
                                    "unit", "warehouseId", "purchasePrice")),
                    new TriggerInfo(EventTypes.PURCHASE_REQUEST_SUBMITTED, "Заявка на закупку отправлена",
                            List.of("requestId", "requestNumber", "estimatedTotal", "itemsCount", "source", "reason",
                                    "requestedBy")),
                    new TriggerInfo(EventTypes.PURCHASE_ORDER_RECEIVED, "Товар от поставщика принят",
                            List.of("purchaseOrderId", "purchaseOrderNumber", "supplierName", "total", "complete")),
                    new TriggerInfo(EventTypes.MARKETPLACE_ORDER_IMPORTED, "Импортирован заказ с маркетплейса",
                            List.of("orderId", "orderNumber", "externalRef", "marketplace", "total")),
                    new TriggerInfo("manual", "Ручной запуск", List.of())),
            List.of(new Item("TRIGGER", "Старт"), new Item("CONDITION", "Условие"), new Item("ACTION", "Действие"),
                    new Item("NOTIFY", "Уведомление"), new Item("APPROVAL", "Согласование"),
                    new Item("TASK", "Задача сотруднику"), new Item("DELAY", "Задержка"), new Item("END", "Конец")),
            List.of(new Item("SET_ORDER_STATUS", "Изменить статус заказа"),
                    new Item("CREATE_PURCHASE_REQUEST", "Создать заявку на закупку"),
                    new Item("DECIDE_PURCHASE_REQUEST", "Согласовать/отклонить заявку на закупку"),
                    new Item("SET_VARIABLE", "Установить переменную процесса")),
            List.of(new Item("EQ", "равно"), new Item("NEQ", "не равно"), new Item("GT", "больше"),
                    new Item("GTE", "больше или равно"), new Item("LT", "меньше"), new Item("LTE", "меньше или равно"),
                    new Item("CONTAINS", "содержит"), new Item("IN", "одно из (через запятую)"),
                    new Item("IS_EMPTY", "пусто"), new Item("IS_NOT_EMPTY", "заполнено")),
            List.of(new Item("EMAIL", "Электронная почта"), new Item("TELEGRAM", "Telegram"),
                    new Item("WEBHOOK", "Webhook (HTTP)"), new Item("SMS", "SMS")),
            List.of("ADMIN", "MANAGER", "ACCOUNTANT", "EMPLOYEE"),
            List.of(new Item("PENDING_APPROVAL", "На согласовании"), new Item("CONFIRMED", "Подтверждён"),
                    new Item("SHIPPED", "Отгружен"), new Item("CANCELLED", "Отменён"), new Item("DRAFT", "Черновик")));

    private static List<String> concat(List<String> base, String... more) {
        List<String> all = new java.util.ArrayList<>(base);
        all.addAll(List.of(more));
        return List.copyOf(all);
    }
}
