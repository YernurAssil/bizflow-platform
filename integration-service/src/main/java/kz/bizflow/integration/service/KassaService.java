package kz.bizflow.integration.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import kz.bizflow.common.events.DomainEvent;
import kz.bizflow.integration.domain.Connector;
import kz.bizflow.integration.domain.FiscalReceipt;
import kz.bizflow.integration.domain.IntegrationLog;
import kz.bizflow.integration.repository.ConnectorRepository;
import kz.bizflow.integration.repository.FiscalReceiptRepository;
import kz.bizflow.integration.repository.IntegrationLogRepository;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Адаптер онлайн-кассы (передача чека в ОФД). При поступлении оплаты наличными, картой или Kaspi QR
 * формируется фискальный чек. Формат запроса — обобщённый REST (позиции, сумма, способ оплаты);
 * для конкретного провайдера (Webkassa, ReKassa и др.) достаточно указать apiUrl и токен в настройках
 * подключения. Если apiUrl не задан, касса работает в режиме имитации и присваивает чеку тестовый номер.
 */
@Service
public class KassaService {

    private final ConnectorRepository connectors;
    private final FiscalReceiptRepository receipts;
    private final IntegrationLogRepository logs;
    private final ObjectMapper mapper;
    private final RestClient http;

    public KassaService(ConnectorRepository connectors, FiscalReceiptRepository receipts,
                        IntegrationLogRepository logs, ObjectMapper mapper) {
        this.connectors = connectors;
        this.receipts = receipts;
        this.logs = logs;
        this.mapper = mapper;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(5));
        f.setReadTimeout(Duration.ofSeconds(20));
        this.http = RestClient.builder().requestFactory(f).build();
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public void onPayment(DomainEvent event) {
        Map<String, Object> p = event.payload();
        Connector kassa = connectors.findByType(Connector.Type.ONLINE_KASSA).orElse(null);
        String method = String.valueOf(p.get("method"));
        if (kassa == null || !kassa.isEnabled()) {
            return;
        }
        Object methods = kassa.getSettings().get("methods");
        if (methods instanceof List<?> list && !list.contains(method)) {
            return; // безналичный перевод по счёту не требует кассового чека
        }
        BigDecimal amount = new BigDecimal(String.valueOf(p.get("amount")));
        String invoice = (String) p.get("invoiceNumber");
        if (receipts.existsByInvoiceNumberAndAmountAndStatusIn(invoice, amount, List.of("FISCALIZED", "SIMULATED"))) {
            return; // идемпотентность при повторной доставке события
        }
        FiscalReceipt r = new FiscalReceipt();
        r.setOrderNumber(String.valueOf(p.get("orderNumber")));
        r.setInvoiceNumber(invoice);
        r.setPaymentMethod(method);
        r.setAmount(amount);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("cashboxId", kassa.setting("cashboxId"));
        body.put("operation", "SELL");
        body.put("externalId", invoice + "-" + amount.toPlainString());
        body.put("paymentType", method);
        body.put("total", amount);
        body.put("positions", p.getOrDefault("items", List.of()));
        long start = System.nanoTime();
        String apiUrl = kassa.setting("apiUrl");
        try {
            String request = mapper.writeValueAsString(body);
            if (apiUrl == null || apiUrl.isBlank()) {
                r.setStatus("SIMULATED");
                r.setFiscalNumber("SIM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
                logs.save(new IntegrationLog("ONLINE_KASSA", "OUT", "fiscalize", IntegrationLog.Status.SIMULATED,
                        invoice, request, "fiscalNumber=" + r.getFiscalNumber(), null, elapsed(start)));
            } else {
                Map<String, Object> resp = http.post().uri(apiUrl).contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + (kassa.hasSecret() ? kassa.getSecret() : ""))
                        .body(request).retrieve().body(Map.class);
                r.setStatus("FISCALIZED");
                r.setFiscalNumber(resp == null ? null : String.valueOf(resp.getOrDefault("fiscalNumber",
                        resp.getOrDefault("checkNumber", ""))));
                r.setTicketUrl(resp == null ? null : (String) resp.get("ticketUrl"));
                logs.save(new IntegrationLog("ONLINE_KASSA", "OUT", "fiscalize", IntegrationLog.Status.SUCCESS,
                        invoice, request, mapper.writeValueAsString(resp), null, elapsed(start)));
            }
            kassa.setLastStatus(r.getStatus());
        } catch (Exception e) {
            r.setStatus("FAILED");
            r.setError(e.getMessage());
            kassa.setLastStatus("FAILED");
            logs.save(new IntegrationLog("ONLINE_KASSA", "OUT", "fiscalize", IntegrationLog.Status.FAILED, invoice,
                    null, null, e.getMessage(), elapsed(start)));
        }
        kassa.setLastUsedAt(Instant.now());
        receipts.save(r);
    }

    private static long elapsed(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }
}
