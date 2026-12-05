package kz.bizflow.common.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * Настройки JWT и публичных (не требующих токена) путей.
 * Секрет задаётся в Base64 (не менее 256 бит) через переменную окружения JWT_SECRET.
 */
@ConfigurationProperties(prefix = "bizflow.security")
public class JwtProperties {

    private String jwtSecret;
    private String issuer = "bizflow";
    private long accessTtlMinutes = 30;
    private long refreshTtlDays = 7;
    private List<String> publicPaths = new ArrayList<>();
    private List<String> allowedOrigins = new ArrayList<>(List.of("http://localhost:4200"));

    public String getJwtSecret() { return jwtSecret; }
    public void setJwtSecret(String jwtSecret) { this.jwtSecret = jwtSecret; }
    public String getIssuer() { return issuer; }
    public void setIssuer(String issuer) { this.issuer = issuer; }
    public long getAccessTtlMinutes() { return accessTtlMinutes; }
    public void setAccessTtlMinutes(long accessTtlMinutes) { this.accessTtlMinutes = accessTtlMinutes; }
    public long getRefreshTtlDays() { return refreshTtlDays; }
    public void setRefreshTtlDays(long refreshTtlDays) { this.refreshTtlDays = refreshTtlDays; }
    public List<String> getPublicPaths() { return publicPaths; }
    public void setPublicPaths(List<String> publicPaths) { this.publicPaths = publicPaths; }
    public List<String> getAllowedOrigins() { return allowedOrigins; }
    public void setAllowedOrigins(List<String> allowedOrigins) { this.allowedOrigins = allowedOrigins; }
}
