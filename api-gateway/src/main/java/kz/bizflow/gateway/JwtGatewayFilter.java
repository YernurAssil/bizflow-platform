package kz.bizflow.gateway;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * Глобальный фильтр шлюза: отклоняет запросы к защищённым маршрутам без валидного access-токена
 * ещё до попадания в микросервисы (первый эшелон защиты), добавляет X-Request-Id для трассировки.
 * Микросервисы повторно проверяют токен (принцип defence in depth).
 */
@Component
public class JwtGatewayFilter implements GlobalFilter, Ordered {

    private static final List<String> PUBLIC = List.of(
            "/api/auth/login", "/api/auth/refresh", "/actuator/health/**", "/api/integrations/webhooks/**");

    private final SecretKey key;
    private final String issuer;
    private final AntPathMatcher matcher = new AntPathMatcher();

    public JwtGatewayFilter(@Value("${bizflow.security.jwt-secret}") String secret,
                            @Value("${bizflow.security.issuer:bizflow}") String issuer) {
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
        this.issuer = issuer;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String requestId = UUID.randomUUID().toString();
        ServerWebExchange withId = exchange.mutate()
                .request(r -> r.header("X-Request-Id", requestId))
                .build();
        withId.getResponse().getHeaders().add("X-Request-Id", requestId);

        String path = exchange.getRequest().getPath().value();
        if (exchange.getRequest().getMethod() == HttpMethod.OPTIONS
                || PUBLIC.stream().anyMatch(p -> matcher.match(p, path))) {
            return chain.filter(withId);
        }
        String header = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith("Bearer ")) {
            return reject(withId.getResponse(), "Требуется аутентификация");
        }
        try {
            var claims = Jwts.parser().verifyWith(key).requireIssuer(issuer).build()
                    .parseSignedClaims(header.substring(7)).getPayload();
            if (!"access".equals(claims.get("typ", String.class))) {
                return reject(withId.getResponse(), "Неверный тип токена");
            }
        } catch (JwtException | IllegalArgumentException e) {
            return reject(withId.getResponse(), "Недействительный или просроченный токен");
        }
        return chain.filter(withId);
    }

    private Mono<Void> reject(ServerHttpResponse response, String message) {
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"status\":401,\"code\":\"UNAUTHORIZED\",\"message\":\"" + message + "\"}";
        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return -100;
    }
}
