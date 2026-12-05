package kz.bizflow.common.security;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;

/**
 * Добавляет сервисный JWT ко всем исходящим межсервисным запросам (RestClient).
 * Получатель проверяет подпись токена так же, как и для пользовательских запросов.
 */
public class ServiceTokenInterceptor implements ClientHttpRequestInterceptor {

    private final JwtService jwtService;
    private final String serviceName;

    public ServiceTokenInterceptor(JwtService jwtService, String serviceName) {
        this.jwtService = jwtService;
        this.serviceName = serviceName;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        request.getHeaders().set(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.generateServiceToken(serviceName));
        return execution.execute(request, body);
    }
}
