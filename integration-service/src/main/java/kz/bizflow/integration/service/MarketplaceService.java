package kz.bizflow.integration.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kz.bizflow.common.events.EventPublisher;
import kz.bizflow.common.events.EventTypes;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.integration.domain.Connector;
import kz.bizflow.integration.domain.IntegrationLog;
import kz.bizflow.integration.repository.ConnectorRepository;
import kz.bizflow.integration.repository.IntegrationLogRepository;
import kz.bizflow.integration.service.InternalClients.ProductInfo;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

/**
 * Приём заказов с маркетплейса. Внешний заказ (артикулы, количество, цена) преобразуется
 * в заказ системы с каналом MARKETPLACE; повторная загрузка того же заказа отклоняется
 * по уникальному внешнему номеру.
 */
@Service
public class MarketplaceService {

    /** Формат входящего заказа маркетплейса. */
    public record MarketplaceOrder(String externalId, String customerName, String customerPhone,
                                   List<Line> items, String comment) {
        public record Line(String sku, BigDecimal quantity, BigDecimal price) {
        }
    }

    private final ConnectorRepository connectors;
    private final IntegrationLogRepository logs;
    private final InternalClients clients;
    private final EventPublisher events;
    private final ObjectMapper mapper;

    public MarketplaceService(ConnectorRepository connectors, IntegrationLogRepository logs, InternalClients clients,
                              EventPublisher events, ObjectMapper mapper) {
        this.connectors = connectors;
        this.logs = logs;
        this.clients = clients;
        this.events = events;
        this.mapper = mapper;
    }

    public Connector connector() {
        Connector c = connectors.findByType(Connector.Type.MARKETPLACE)
                .orElseThrow(() -> ApiException.notFound("Подключение", "MARKETPLACE"));
        if (!c.isEnabled()) {
            throw ApiException.business("CONNECTOR_DISABLED", "Подключение к маркетплейсу отключено");
        }
        return c;
    }

    public JsonNode importOrder(MarketplaceOrder order) {
        Connector c = connector();
        long start = System.nanoTime();
        String request = toJson(order);
        try {
            Map<String, ProductInfo> bySku = clients.productsBySku(order.items().stream()
                            .map(MarketplaceOrder.Line::sku).toList())
                    .stream().collect(Collectors.toMap(p -> p.sku().toUpperCase(), Function.identity()));
            List<Map<String, Object>> items = new ArrayList<>();
            for (MarketplaceOrder.Line line : order.items()) {
                ProductInfo p = bySku.get(line.sku().toUpperCase());
                if (p == null) {
                    throw ApiException.business("UNKNOWN_SKU", "Артикул " + line.sku() + " не найден в каталоге");
                }
                Map<String, Object> item = new HashMap<>();
                item.put("productId", p.id());
                item.put("quantity", line.quantity());
                item.put("price", line.price() != null ? line.price() : p.salePrice());
                items.add(item);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("clientId", Long.valueOf(c.setting("defaultClientId")));
            body.put("warehouseId", c.setting("warehouseId") == null ? null : Long.valueOf(c.setting("warehouseId")));
            body.put("channel", "MARKETPLACE");
            body.put("externalRef", order.externalId());
            body.put("comment", "Маркетплейс: " + order.customerName()
                    + (order.customerPhone() == null ? "" : ", " + order.customerPhone())
                    + (order.comment() == null ? "" : ". " + order.comment()));
            body.put("items", items);
            JsonNode created = clients.createOrder(body);

            logs.save(new IntegrationLog("MARKETPLACE", "IN", "import-order", IntegrationLog.Status.SUCCESS,
                    order.externalId(), request, created.path("number").asText(), null, elapsed(start)));
            c.setLastStatus("SUCCESS");
            c.setLastUsedAt(Instant.now());
            connectors.save(c);

            Map<String, Object> payload = new HashMap<>();
            payload.put("orderId", created.path("id").asLong());
            payload.put("orderNumber", created.path("number").asText());
            payload.put("externalRef", order.externalId());
            payload.put("marketplace", c.setting("name"));
            payload.put("total", created.path("total").decimalValue());
            events.publish(EventTypes.MARKETPLACE_ORDER_IMPORTED, payload);
            return created;
        } catch (RuntimeException e) {
            logs.save(new IntegrationLog("MARKETPLACE", "IN", "import-order", IntegrationLog.Status.FAILED,
                    order.externalId(), request, null, e.getMessage(), elapsed(start)));
            throw e instanceof ApiException ? e : ApiException.business("IMPORT_FAILED",
                    "Не удалось импортировать заказ: " + e.getMessage());
        }
    }

    /** Демонстрационный заказ маркетплейса из 1–3 случайных товаров каталога. */
    public JsonNode simulate() {
        List<ProductInfo> products = clients.productsByIds(LongStream.rangeClosed(1, 30).boxed().toList())
                .stream().filter(ProductInfo::active).toList();
        if (products.isEmpty()) {
            throw ApiException.business("EMPTY_CATALOG", "В каталоге нет активных товаров");
        }
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        List<MarketplaceOrder.Line> lines = new ArrayList<>();
        int count = rnd.nextInt(1, Math.min(3, products.size()) + 1);
        for (int i = 0; i < count; i++) {
            ProductInfo p = products.get(rnd.nextInt(products.size()));
            if (lines.stream().noneMatch(l -> l.sku().equals(p.sku()))) {
                lines.add(new MarketplaceOrder.Line(p.sku(), BigDecimal.valueOf(rnd.nextInt(1, 4)), p.salePrice()));
            }
        }
        String external = "MP-" + System.currentTimeMillis();
        return importOrder(new MarketplaceOrder(external, "Покупатель маркетплейса", "+7 700 000 00 00", lines,
                "Демонстрационный заказ"));
    }

    private String toJson(Object o) {
        try {
            return mapper.writeValueAsString(o);
        } catch (Exception e) {
            return String.valueOf(o);
        }
    }

    private static long elapsed(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }
}
