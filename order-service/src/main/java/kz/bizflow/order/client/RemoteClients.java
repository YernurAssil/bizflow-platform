package kz.bizflow.order.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import kz.bizflow.common.security.JwtService;
import kz.bizflow.common.security.ServiceTokenInterceptor;
import kz.bizflow.common.web.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

/**
 * Клиенты межсервисного взаимодействия (синхронный REST через Service Discovery).
 * Вызовы защищены Circuit Breaker (Resilience4j): при серии отказов склада цепь размыкается,
 * и заказы быстро получают понятную ошибку вместо зависания.
 * Бизнес-ошибки (4xx) не считаются отказами и не влияют на состояние цепи.
 */
public final class RemoteClients {

    private RemoteClients() {
    }

    public record ProductInfo(Long id, String sku, String name, String unit, BigDecimal salePrice,
                              BigDecimal purchasePrice, BigDecimal available, boolean active) {
    }

    public record ClientBrief(Long id, String name, String segment, String email) {
    }

    public record StockLine(Long productId, BigDecimal quantity, BigDecimal unitCost) {
    }

    public record StockOperation(String documentRef, Long warehouseId, List<StockLine> lines) {
    }

    @Configuration
    public static class Config {

        @Bean
        @LoadBalanced
        public RestClient.Builder loadBalancedRestClientBuilder() {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(Duration.ofSeconds(3));
            factory.setReadTimeout(Duration.ofSeconds(10));
            return RestClient.builder().requestFactory(factory);
        }

        @Bean
        public CircuitBreaker inventoryCircuitBreaker() {
            return CircuitBreaker.of("inventory", CircuitBreakerConfig.custom()
                    .slidingWindowSize(20)
                    .minimumNumberOfCalls(5)
                    .failureRateThreshold(50)
                    .waitDurationInOpenState(Duration.ofSeconds(15))
                    .ignoreExceptions(ApiException.class)
                    .build());
        }
    }

    @Component
    public static class InventoryClient {

        private final RestClient rest;
        private final CircuitBreaker breaker;
        private final ObjectMapper mapper;

        public InventoryClient(RestClient.Builder builder, JwtService jwt, CircuitBreaker inventoryCircuitBreaker,
                               ObjectMapper mapper, @Value("${bizflow.services.inventory}") String baseUrl) {
            this.rest = builder.clone().baseUrl(baseUrl)
                    .requestInterceptor(new ServiceTokenInterceptor(jwt, "order-service")).build();
            this.breaker = inventoryCircuitBreaker;
            this.mapper = mapper;
        }

        public List<ProductInfo> products(Collection<Long> ids) {
            return call(() -> rest.post().uri("/internal/products/batch").body(ids).retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> translate(res, mapper))
                    .body(new ParameterizedTypeReference<List<ProductInfo>>() {
                    }));
        }

        public void reserve(StockOperation op) {
            post("/internal/stock/reserve", op);
        }

        public void release(StockOperation op) {
            post("/internal/stock/release", op);
        }

        public void ship(StockOperation op) {
            post("/internal/stock/ship", op);
        }

        private void post(String path, StockOperation op) {
            call(() -> rest.post().uri(path).body(op).retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> translate(res, mapper))
                    .toBodilessEntity());
        }

        private <T> T call(Supplier<T> supplier) {
            try {
                return breaker.executeSupplier(supplier);
            } catch (ApiException e) {
                throw e;
            } catch (Exception e) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "INVENTORY_UNAVAILABLE",
                        "Складской сервис временно недоступен, повторите операцию позже");
            }
        }
    }

    @Component
    public static class CrmClient {

        private final RestClient rest;
        private final ObjectMapper mapper;

        public CrmClient(RestClient.Builder builder, JwtService jwt, ObjectMapper mapper,
                         @Value("${bizflow.services.crm}") String baseUrl) {
            this.rest = builder.clone().baseUrl(baseUrl)
                    .requestInterceptor(new ServiceTokenInterceptor(jwt, "order-service")).build();
            this.mapper = mapper;
        }

        public ClientBrief client(Long id) {
            try {
                return rest.get().uri("/internal/clients/{id}", id).retrieve()
                        .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> translate(res, mapper))
                        .body(ClientBrief.class);
            } catch (ApiException e) {
                throw e;
            } catch (Exception e) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "CRM_UNAVAILABLE",
                        "Сервис CRM временно недоступен");
            }
        }
    }

    /** Преобразует ответ 4xx удалённого сервиса в ApiException с исходным кодом и сообщением. */
    static void translate(ClientHttpResponse res, ObjectMapper mapper) throws IOException {
        String code = "REMOTE_ERROR";
        String message = "Ошибка удалённого сервиса";
        try {
            JsonNode node = mapper.readTree(res.getBody());
            code = node.path("code").asText(code);
            message = node.path("message").asText(message);
        } catch (IOException ignored) {
            // тело ответа не в формате ErrorResponse
        }
        throw new ApiException(HttpStatus.valueOf(res.getStatusCode().value()), code, message);
    }
}
