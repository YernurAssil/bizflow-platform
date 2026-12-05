package kz.bizflow.workflow.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kz.bizflow.common.events.EventPublisher;
import kz.bizflow.common.events.EventTypes;
import kz.bizflow.common.security.JwtService;
import kz.bizflow.common.security.ServiceTokenInterceptor;
import kz.bizflow.workflow.model.ProcessGraph.Node;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Исполнитель действий (ACTION) и уведомлений (NOTIFY). Действия обращаются к бизнес-сервисам
 * через внутренний API с сервисным токеном; уведомления отправляются асинхронно командой
 * {@code notification.send} в integration-service через RabbitMQ.
 */
@Component
public class ActionExecutor {

    /** Команда отправки уведомления (обрабатывается integration-service). */
    public record NotificationCommand(String channel, String to, String subject, String message,
                                      String source, Long processInstanceId) {
    }

    /** Результат действия: текст для журнала и переменные, добавляемые в контекст. */
    public record Outcome(String message, Map<String, Object> variables) {
    }

    private final RestClient orders;
    private final RestClient procurement;
    private final EventPublisher events;
    private final TemplateRenderer templates;
    private final ObjectMapper mapper;

    public ActionExecutor(@LoadBalanced RestClient.Builder builder, JwtService jwt, EventPublisher events,
                          TemplateRenderer templates, ObjectMapper mapper,
                          @Value("${bizflow.services.orders}") String ordersUrl,
                          @Value("${bizflow.services.procurement}") String procurementUrl) {
        ServiceTokenInterceptor token = new ServiceTokenInterceptor(jwt, "workflow-service");
        this.orders = builder.clone().baseUrl(ordersUrl).requestInterceptor(token).build();
        this.procurement = builder.clone().baseUrl(procurementUrl).requestInterceptor(token).build();
        this.events = events;
        this.templates = templates;
        this.mapper = mapper;
    }

    public Outcome execute(Node node, Map<String, Object> ctx) {
        String action = node.str("action");
        return switch (action) {
            case "SET_ORDER_STATUS" -> setOrderStatus(node, ctx);
            case "CREATE_PURCHASE_REQUEST" -> createPurchaseRequest(node, ctx);
            case "DECIDE_PURCHASE_REQUEST" -> decidePurchaseRequest(node, ctx);
            case "SET_VARIABLE" -> {
                String name = node.str("name");
                String value = templates.render(node.str("value", ""), ctx);
                yield new Outcome("Переменная " + name + " = " + value, Map.of(name, value));
            }
            default -> throw new IllegalStateException("Неизвестное действие: " + action);
        };
    }

    public Outcome notify(Node node, Map<String, Object> ctx, Long instanceId) {
        NotificationCommand cmd = new NotificationCommand(
                node.str("channel"),
                templates.render(node.str("to", ""), ctx),
                templates.render(node.str("subject", "BizFlow"), ctx),
                templates.render(node.str("message"), ctx),
                "workflow", instanceId);
        events.sendCommand(EventTypes.CMD_SEND_NOTIFICATION, cmd);
        return new Outcome("Уведомление " + cmd.channel() + (cmd.to().isBlank() ? "" : " → " + cmd.to())
                + ": " + cmd.message(), Map.of());
    }

    private Outcome setOrderStatus(Node node, Map<String, Object> ctx) {
        Object orderId = required(ctx, "orderId");
        String status = node.str("status");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status);
        body.put("comment", templates.render(node.str("comment", "Бизнес-процесс"), ctx));
        JsonNode result = post(orders, "/internal/orders/{id}/status", body, orderId);
        return new Outcome("Заказ " + ctx.getOrDefault("orderNumber", orderId) + " переведён в статус " + status,
                Map.of("orderStatus", result.path("status").asText(status)));
    }

    private Outcome createPurchaseRequest(Node node, Map<String, Object> ctx) {
        Object productId = required(ctx, node.str("productField", "productId"));
        Object qty = ctx.get(node.str("quantityField", "suggestedQuantity"));
        BigDecimal quantity = qty == null ? new BigDecimal(node.str("quantity", "1")) : new BigDecimal(qty.toString());
        Map<String, Object> body = new HashMap<>();
        body.put("productId", productId);
        body.put("quantity", quantity);
        body.put("reason", templates.render(node.str("reason", "Автозаказ"), ctx));
        JsonNode result = post(procurement, "/internal/purchase-requests", body);
        return new Outcome("Создана заявка на закупку " + result.path("number").asText(),
                Map.of("purchaseRequestId", result.path("id").asLong(),
                        "purchaseRequestNumber", result.path("number").asText()));
    }

    private Outcome decidePurchaseRequest(Node node, Map<String, Object> ctx) {
        Object requestId = required(ctx, "requestId");
        boolean approved = Boolean.parseBoolean(node.str("approved", "true"));
        Map<String, Object> body = new HashMap<>();
        body.put("approved", approved);
        body.put("comment", templates.render(node.str("comment", ""), ctx));
        post(procurement, "/internal/purchase-requests/{id}/decision", body, requestId);
        return new Outcome("Заявка " + ctx.getOrDefault("requestNumber", requestId)
                + (approved ? " согласована" : " отклонена"), Map.of());
    }

    private JsonNode post(RestClient client, String uri, Object body, Object... vars) {
        JsonNode result = client.post().uri(uri, vars).body(body).retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    String msg = "HTTP " + res.getStatusCode().value();
                    try {
                        msg = mapper.readTree(res.getBody()).path("message").asText(msg);
                    } catch (Exception ignored) {
                        // тело ответа не JSON
                    }
                    throw new IllegalStateException(msg);
                })
                .body(JsonNode.class);
        return result == null ? mapper.missingNode() : result;
    }

    private static Object required(Map<String, Object> ctx, String key) {
        Object v = ctx.get(key);
        if (v == null) {
            throw new IllegalStateException("В контексте процесса нет переменной " + key);
        }
        return v;
    }

    @Configuration
    static class ClientConfig {
        @Bean
        @LoadBalanced
        RestClient.Builder loadBalancedRestClientBuilder() {
            return RestClient.builder();
        }
    }
}
