package kz.bizflow.integration.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.common.web.PageResponse;
import kz.bizflow.integration.adapter.ChannelAdapters;
import kz.bizflow.integration.adapter.ChannelAdapters.Message;
import kz.bizflow.integration.domain.Connector;
import kz.bizflow.integration.domain.FiscalReceipt;
import kz.bizflow.integration.domain.IntegrationLog;
import kz.bizflow.integration.repository.ConnectorRepository;
import kz.bizflow.integration.repository.FiscalReceiptRepository;
import kz.bizflow.integration.repository.IntegrationLogRepository;
import kz.bizflow.integration.service.MarketplaceService;
import kz.bizflow.integration.service.MarketplaceService.MarketplaceOrder;
import kz.bizflow.integration.service.NotificationService;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Панель управления и мониторинга интеграций, входящий webhook маркетплейса. */
@RestController
@Tag(name = "Интеграции")
public class IntegrationController {

    public record ConnectorDto(Long id, Connector.Type type, String name, boolean enabled, Map<String, Object> settings,
                               boolean hasSecret, String lastStatus, Instant lastUsedAt) {
        static ConnectorDto from(Connector c) {
            // секрет никогда не возвращается клиенту — только признак его наличия
            return new ConnectorDto(c.getId(), c.getType(), c.getName(), c.isEnabled(), c.getSettings(), c.hasSecret(),
                    c.getLastStatus(), c.getLastUsedAt());
        }
    }

    public record ConnectorUpdate(@NotBlank @Size(max = 100) String name, boolean enabled,
                                  Map<String, Object> settings, @Size(max = 1000) String secret,
                                  boolean clearSecret) {
    }

    public record TestRequest(@Size(max = 200) String to, @Size(max = 2000) String message) {
    }

    private final ConnectorRepository connectors;
    private final IntegrationLogRepository logs;
    private final FiscalReceiptRepository receipts;
    private final NotificationService notifications;
    private final MarketplaceService marketplace;
    private final ObjectMapper mapper;

    public IntegrationController(ConnectorRepository connectors, IntegrationLogRepository logs,
                                 FiscalReceiptRepository receipts, NotificationService notifications,
                                 MarketplaceService marketplace, ObjectMapper mapper) {
        this.connectors = connectors;
        this.logs = logs;
        this.receipts = receipts;
        this.notifications = notifications;
        this.marketplace = marketplace;
        this.mapper = mapper;
    }

    @GetMapping("/api/integrations/connectors")
    @PreAuthorize("hasAuthority('INTEGRATION_ADMIN')")
    @Transactional(readOnly = true)
    public List<ConnectorDto> connectors() {
        return connectors.findAllByOrderByIdAsc().stream().map(ConnectorDto::from).toList();
    }

    @PutMapping("/api/integrations/connectors/{id}")
    @PreAuthorize("hasAuthority('INTEGRATION_ADMIN')")
    @Transactional
    public ConnectorDto update(@PathVariable Long id, @Valid @RequestBody ConnectorUpdate req) {
        Connector c = connectors.findById(id).orElseThrow(() -> ApiException.notFound("Подключение", id));
        c.setName(req.name());
        c.setEnabled(req.enabled());
        if (req.settings() != null) {
            c.setSettings(new HashMap<>(req.settings()));
        }
        if (req.clearSecret()) {
            c.setSecret(null);
        } else if (req.secret() != null && !req.secret().isBlank()) {
            c.setSecret(req.secret());
        }
        return ConnectorDto.from(c);
    }

    @Operation(summary = "Тестовая отправка через подключение")
    @PostMapping("/api/integrations/connectors/{id}/test")
    @PreAuthorize("hasAuthority('INTEGRATION_ADMIN')")
    public IntegrationLog test(@PathVariable Long id, @Valid @RequestBody TestRequest req) {
        Connector c = connectors.findById(id).orElseThrow(() -> ApiException.notFound("Подключение", id));
        if (c.getType() == Connector.Type.ONLINE_KASSA || c.getType() == Connector.Type.MARKETPLACE) {
            throw ApiException.badRequest("Для этого подключения используйте сценарий оплаты или импорта заказа");
        }
        return notifications.send(c.getType().name(), new Message(req.to(), "Тестовое сообщение BizFlow",
                req.message() == null ? "Проверка подключения BizFlow" : req.message(), Map.of("test", true)), "test");
    }

    @GetMapping("/api/integrations/logs")
    @PreAuthorize("hasAuthority('INTEGRATION_ADMIN')")
    public PageResponse<IntegrationLog> logs(@RequestParam(required = false) String type,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "50") int size) {
        PageRequest pr = PageRequest.of(page, Math.min(size, 200));
        return PageResponse.of(type == null ? logs.findAllByOrderByCreatedAtDesc(pr)
                : logs.findByConnectorTypeOrderByCreatedAtDesc(type, pr), l -> l);
    }

    @GetMapping("/api/integrations/stats")
    @PreAuthorize("hasAuthority('INTEGRATION_ADMIN')")
    public List<Map<String, Object>> stats() {
        return logs.stats().stream().map(r -> Map.<String, Object>of("type", r[0], "status", r[1], "count", r[2]))
                .toList();
    }

    @GetMapping("/api/integrations/receipts")
    @PreAuthorize("hasAuthority('INTEGRATION_ADMIN') or hasAuthority('PAYMENT_WRITE')")
    public List<FiscalReceipt> receipts() {
        return receipts.findTop100ByOrderByCreatedAtDesc();
    }

    @Operation(summary = "Загрузить демонстрационный заказ с маркетплейса")
    @PostMapping("/api/integrations/marketplace/simulate")
    @PreAuthorize("hasAuthority('INTEGRATION_ADMIN') or hasAuthority('ORDER_WRITE')")
    public JsonNode simulateMarketplace() {
        return marketplace.simulate();
    }

    /**
     * Входящий webhook маркетплейса. Доступен без JWT, но подлинность проверяется подписью
     * HMAC-SHA256 тела запроса секретом подключения (заголовок X-Signature: sha256=...).
     */
    @Operation(summary = "Входящий webhook маркетплейса (подпись HMAC-SHA256)")
    @PostMapping("/api/integrations/webhooks/marketplace")
    public JsonNode marketplaceWebhook(@RequestBody String rawBody,
                                       @RequestHeader(value = "X-Signature", required = false) String signature) {
        Connector c = marketplace.connector();
        if (!c.hasSecret()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "WEBHOOK_DISABLED",
                    "Для приёма webhook задайте секрет в настройках подключения");
        }
        String expected = ChannelAdapters.sign(c.getSecret(), rawBody);
        if (signature == null || !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_SIGNATURE", "Неверная подпись запроса");
        }
        try {
            return marketplace.importOrder(mapper.readValue(rawBody, MarketplaceOrder.class));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw ApiException.badRequest("Некорректный формат заказа");
        }
    }
}
