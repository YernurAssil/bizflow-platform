package kz.bizflow.procurement.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

/** Клиент складского сервиса для модуля закупок. */
@Component
public class InventoryClient {

    public record ProductInfo(Long id, String sku, String name, String unit, BigDecimal salePrice,
                              BigDecimal purchasePrice, BigDecimal available, boolean active) {
    }

    public record StockLine(Long productId, BigDecimal quantity, BigDecimal unitCost) {
    }

    public record StockOperation(String documentRef, Long warehouseId, List<StockLine> lines) {
    }

    private final RestClient rest;
    private final ObjectMapper mapper;

    public InventoryClient(@LoadBalanced RestClient.Builder builder, JwtService jwt, ObjectMapper mapper,
                           @Value("${bizflow.services.inventory}") String baseUrl) {
        this.rest = builder.clone().baseUrl(baseUrl)
                .requestInterceptor(new ServiceTokenInterceptor(jwt, "procurement-service")).build();
        this.mapper = mapper;
    }

    public List<ProductInfo> products(Collection<Long> ids) {
        try {
            return rest.post().uri("/internal/products/batch").body(ids).retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> fail(res.getBody().readAllBytes()))
                    .body(new ParameterizedTypeReference<List<ProductInfo>>() {
                    });
        } catch (RestClientException e) {
            throw unavailable();
        }
    }

    public void receive(StockOperation op) {
        try {
            rest.post().uri("/internal/stock/receive").body(op).retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> fail(res.getBody().readAllBytes()))
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw unavailable();
        }
    }

    private void fail(byte[] body) throws IOException {
        JsonNode node = mapper.readTree(body);
        throw ApiException.business(node.path("code").asText("REMOTE_ERROR"),
                node.path("message").asText("Ошибка складского сервиса"));
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "INVENTORY_UNAVAILABLE",
                "Складской сервис временно недоступен");
    }

    @Configuration
    static class Config {
        @Bean
        @LoadBalanced
        RestClient.Builder loadBalancedRestClientBuilder() {
            return RestClient.builder();
        }
    }
}
