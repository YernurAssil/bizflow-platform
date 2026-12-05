package kz.bizflow.auth.service;

import kz.bizflow.auth.domain.AuthAudit;
import kz.bizflow.auth.domain.User;
import kz.bizflow.auth.repository.AuthAuditRepository;
import kz.bizflow.auth.repository.UserRepository;
import kz.bizflow.auth.web.AuthDtos.TokenResponse;
import kz.bizflow.auth.web.AuthDtos.UserDto;
import kz.bizflow.common.security.AuthUser;
import kz.bizflow.common.security.JwtProperties;
import kz.bizflow.common.security.JwtService;
import kz.bizflow.common.web.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Аутентификация: проверка пароля (BCrypt), блокировка после N неудачных попыток,
 * выпуск пары токенов access/refresh, журналирование событий входа.
 */
@Service
public class AuthService {

    /** Сообщение одинаково для «нет пользователя» и «неверный пароль» — защита от перебора логинов. */
    private static final String BAD_CREDENTIALS = "Неверный логин или пароль";

    private final UserRepository users;
    private final AuthAuditRepository audit;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final int maxAttempts;
    private final int lockMinutes;
    private final String dummyHash;

    public AuthService(UserRepository users, AuthAuditRepository audit, PasswordEncoder passwordEncoder,
                       PasswordPolicy passwordPolicy, JwtService jwtService, JwtProperties jwtProperties,
                       @Value("${bizflow.login.max-attempts:5}") int maxAttempts,
                       @Value("${bizflow.login.lock-minutes:15}") int lockMinutes) {
        this.users = users;
        this.audit = audit;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
        this.maxAttempts = maxAttempts;
        this.lockMinutes = lockMinutes;
        this.dummyHash = passwordEncoder.encode("timing-equalizer-" + System.nanoTime());
    }

    @Transactional(noRollbackFor = ApiException.class)
    public TokenResponse login(String username, String password, String ip) {
        User user = users.findByUsernameIgnoreCase(username.trim()).orElse(null);
        if (user == null) {
            // фиктивная проверка выравнивает время ответа (защита от timing-атаки на перечисление логинов)
            passwordEncoder.matches(password, dummyHash);
            audit.save(new AuthAudit(username, "LOGIN_FAILED", ip, "unknown user"));
            throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", BAD_CREDENTIALS);
        }
        if (!user.isActive()) {
            audit.save(new AuthAudit(user.getUsername(), "LOGIN_FAILED", ip, "inactive"));
            throw new ApiException(HttpStatus.UNAUTHORIZED, "USER_DISABLED", "Учётная запись отключена");
        }
        if (user.isLocked()) {
            audit.save(new AuthAudit(user.getUsername(), "LOGIN_FAILED", ip, "locked"));
            throw new ApiException(HttpStatus.LOCKED, "USER_LOCKED",
                    "Учётная запись временно заблокирована из-за неудачных попыток входа");
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            user.setFailedAttempts(user.getFailedAttempts() + 1);
            if (user.getFailedAttempts() >= maxAttempts) {
                user.setLockedUntil(Instant.now().plus(Duration.ofMinutes(lockMinutes)));
                user.setFailedAttempts(0);
                audit.save(new AuthAudit(user.getUsername(), "LOCKED", ip, "too many attempts"));
            } else {
                audit.save(new AuthAudit(user.getUsername(), "LOGIN_FAILED", ip, "bad password"));
            }
            throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", BAD_CREDENTIALS);
        }
        user.setFailedAttempts(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(Instant.now());
        audit.save(new AuthAudit(user.getUsername(), "LOGIN_SUCCESS", ip, null));
        return issueTokens(user);
    }

    /** Обновление пары токенов. Роли перечитываются из БД — изменения прав применяются без повторного входа. */
    @Transactional
    public TokenResponse refresh(String refreshToken, String ip) {
        AuthUser fromToken;
        try {
            fromToken = jwtService.parse(refreshToken, JwtService.TYPE_REFRESH);
        } catch (JwtService.InvalidTokenException e) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Сессия истекла, войдите снова");
        }
        User user = users.findById(fromToken.id())
                .filter(User::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN",
                        "Сессия истекла, войдите снова"));
        audit.save(new AuthAudit(user.getUsername(), "REFRESH", ip, null));
        return issueTokens(user);
    }

    @Transactional(readOnly = true)
    public UserDto me(Long userId) {
        return users.findById(userId).map(UserDto::from)
                .orElseThrow(() -> ApiException.notFound("Пользователь", userId));
    }

    @Transactional
    public void changePassword(Long userId, String current, String newPassword) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("Пользователь", userId));
        if (!passwordEncoder.matches(current, user.getPasswordHash())) {
            throw ApiException.business("BAD_CREDENTIALS", "Текущий пароль указан неверно");
        }
        passwordPolicy.validate(user.getUsername(), newPassword);
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        audit.save(new AuthAudit(user.getUsername(), "PASSWORD_CHANGED", null, null));
    }

    private TokenResponse issueTokens(User user) {
        AuthUser principal = new AuthUser(user.getId(), user.getUsername(), user.getFullName(),
                user.roleCodes(), user.permissionCodes());
        return new TokenResponse(
                jwtService.generateAccessToken(principal),
                jwtService.generateRefreshToken(principal),
                jwtProperties.getAccessTtlMinutes() * 60,
                UserDto.from(user));
    }
}
