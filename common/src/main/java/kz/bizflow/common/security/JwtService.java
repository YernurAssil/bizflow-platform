package kz.bizflow.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Выпуск и проверка JSON Web Token (HMAC-SHA256).
 * Один и тот же секрет используется во всех сервисах, поэтому каждый сервис
 * может самостоятельно (без обращения к auth-service) проверить подпись токена.
 */
public class JwtService {

    public static final String CLAIM_UID = "uid";
    public static final String CLAIM_NAME = "name";
    public static final String CLAIM_ROLES = "roles";
    public static final String CLAIM_PERMS = "perms";
    public static final String CLAIM_TYPE = "typ";
    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";

    private final JwtProperties properties;
    private final SecretKey key;

    public JwtService(JwtProperties properties) {
        if (properties.getJwtSecret() == null || properties.getJwtSecret().isBlank()) {
            throw new IllegalStateException("Не задан bizflow.security.jwt-secret (JWT_SECRET)");
        }
        this.properties = properties;
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(properties.getJwtSecret()));
    }

    public String generateAccessToken(AuthUser user) {
        return build(user, TYPE_ACCESS, Duration.ofMinutes(properties.getAccessTtlMinutes()));
    }

    public String generateRefreshToken(AuthUser user) {
        return build(user, TYPE_REFRESH, Duration.ofDays(properties.getRefreshTtlDays()));
    }

    /** Короткоживущий токен для межсервисного взаимодействия (роль SYSTEM, все разрешения). */
    public String generateServiceToken(String serviceName) {
        AuthUser system = new AuthUser(0L, serviceName, serviceName, List.of(Roles.SYSTEM), Permissions.ALL);
        return build(system, TYPE_ACCESS, Duration.ofMinutes(5));
    }

    private String build(AuthUser user, String type, Duration ttl) {
        Instant now = Instant.now();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(properties.getIssuer())
                .subject(user.username())
                .claim(CLAIM_UID, user.id())
                .claim(CLAIM_NAME, user.fullName())
                .claim(CLAIM_ROLES, user.roles())
                .claim(CLAIM_PERMS, user.permissions())
                .claim(CLAIM_TYPE, type)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)))
                .signWith(key)
                .compact();
    }

    /** Проверяет подпись, срок действия, издателя и тип токена. */
    public AuthUser parse(String token, String expectedType) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .requireIssuer(properties.getIssuer())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            if (!expectedType.equals(claims.get(CLAIM_TYPE, String.class))) {
                throw new InvalidTokenException("Неверный тип токена");
            }
            Number uid = claims.get(CLAIM_UID, Number.class);
            return new AuthUser(
                    uid == null ? null : uid.longValue(),
                    claims.getSubject(),
                    claims.get(CLAIM_NAME, String.class),
                    toStringList(claims.get(CLAIM_ROLES)),
                    toStringList(claims.get(CLAIM_PERMS)));
        } catch (JwtException | IllegalArgumentException e) {
            throw new InvalidTokenException("Недействительный токен: " + e.getMessage());
        }
    }

    public AuthUser parseAccessToken(String token) {
        return parse(token, TYPE_ACCESS);
    }

    private static List<String> toStringList(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of();
    }

    public static class InvalidTokenException extends RuntimeException {
        public InvalidTokenException(String message) {
            super(message);
        }
    }
}
