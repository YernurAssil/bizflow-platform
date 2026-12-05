package kz.bizflow.integration.service;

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
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Вызовы внутренних API заказов и склада (импорт заказов с маркетплейса). */
@Component
public class InternalClients {

    public record ProductInfo(Long id, String sku, String name, String unit, BigDecimal salePrice,
                              BigDecimal purchasePrice, BigDecimal available, boolean active) {
    }

    private final RestClient orders;
    private final RestClient inventory;
    private final ObjectMapper mapper;

    public InternalClients(@LoadBalanced RestClient.Builder builder, JwtService jwt, ObjectMapper mapper,
                           @Value("${bizflow.services.orders}") String ordersUrl,
                           @Value("${bizflow.services.inventory}") String inventoryUrl) {
        ServiceTokenInterceptor token = new ServiceTokenInterceptor(jwt, "integration-service");
        this.orders = builder.clone().baseUrl(ordersUrl).requestInterceptor(token).build();
        this.inventory = builder.clone().baseUrl(inventoryUrl).requestInterceptor(token).build();
        this.mapper = mapper;
    }

    public List<ProductInfo> productsBySku(List<String> skus) {
        return inventory.post().uri("/internal/products/by-sku").body(skus).retrieve()
                .body(new ParameterizedTypeReference<List<ProductInfo>>() {
                });
    }

    public List<ProductInfo> productsByIds(List<Long> ids) {
        return inventory.post().uri("/internal/products/batch").body(ids).retrieve()
                .body(new ParameterizedTypeReference<List<ProductInfo>>() {
                });
    }

    public JsonNode createOrder(Map<String, Object> order) {
        return orders.post().uri("/internal/orders").body(order).retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    JsonNode err = mapper.readTree(res.getBody());
                    throw ApiException.business(err.path("code").asText("ORDER_ERROR"),
                            err.path("message").asText("Не удалось создать заказ"));
                })
                .body(JsonNode.class);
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
