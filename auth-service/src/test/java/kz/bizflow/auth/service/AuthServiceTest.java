package kz.bizflow.auth.service;

import kz.bizflow.auth.domain.Role;
import kz.bizflow.auth.domain.User;
import kz.bizflow.auth.repository.AuthAuditRepository;
import kz.bizflow.auth.repository.UserRepository;
import kz.bizflow.auth.web.AuthDtos.TokenResponse;
import kz.bizflow.common.security.AuthUser;
import kz.bizflow.common.security.JwtProperties;
import kz.bizflow.common.security.JwtService;
import kz.bizflow.common.web.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private UserRepository users;
    private AuthService service;
    private JwtService jwtService;
    private User user;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        AuthAuditRepository audit = mock(AuthAuditRepository.class);
        when(audit.save(any())).thenAnswer(i -> i.getArgument(0));
        JwtProperties props = new JwtProperties();
        props.setJwtSecret(Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes()));
        jwtService = new JwtService(props);
        service = new AuthService(users, audit, encoder, new PasswordPolicy(), jwtService, props, 3, 15);

        Role role = new Role();
        role.setCode("MANAGER");
        role.setPermissions(Set.of("ORDER_READ", "ORDER_WRITE"));
        user = new User();
        user.setId(7L);
        user.setUsername("manager");
        user.setFullName("Тестовый Менеджер");
        user.setPasswordHash(encoder.encode("Secret123"));
        user.setRoles(Set.of(role));
        when(users.findByUsernameIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(users.findByUsernameIgnoreCase("manager")).thenReturn(Optional.of(user));
        when(users.findById(7L)).thenReturn(Optional.of(user));
    }

    @Test
    void loginSuccessIssuesTokensWithRolesAndPermissions() {
        TokenResponse resp = service.login("manager", "Secret123", "127.0.0.1");

        AuthUser parsed = jwtService.parseAccessToken(resp.accessToken());
        assertThat(parsed.username()).isEqualTo("manager");
        assertThat(parsed.roles()).containsExactly("MANAGER");
        assertThat(parsed.permissions()).containsExactlyInAnyOrder("ORDER_READ", "ORDER_WRITE");
        assertThat(user.getLastLoginAt()).isNotNull();
    }

    @Test
    void wrongPasswordIncrementsCounterAndLocksAfterMaxAttempts() {
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> service.login("manager", "wrong", "127.0.0.1"))
                    .isInstanceOf(ApiException.class);
        }
        assertThat(user.isLocked()).isTrue();
        assertThatThrownBy(() -> service.login("manager", "Secret123", "127.0.0.1"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatus()).isEqualTo(HttpStatus.LOCKED);
    }

    @Test
    void unknownUserGetsSameMessageAsWrongPassword() {
        assertThatThrownBy(() -> service.login("ghost", "whatever", "127.0.0.1"))
                .hasMessage("Неверный логин или пароль");
    }

    @Test
    void refreshTokenCannotBeUsedAsAccessToken() {
        TokenResponse resp = service.login("manager", "Secret123", "127.0.0.1");
        assertThatThrownBy(() -> jwtService.parseAccessToken(resp.refreshToken()))
                .isInstanceOf(JwtService.InvalidTokenException.class);
        assertThat(service.refresh(resp.refreshToken(), "127.0.0.1").accessToken()).isNotBlank();
    }

    @Test
    void inactiveUserCannotLogin() {
        user.setActive(false);
        assertThatThrownBy(() -> service.login("manager", "Secret123", "127.0.0.1"))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void expiredLockIsIgnored() {
        user.setLockedUntil(Instant.now().minusSeconds(5));
        assertThat(service.login("manager", "Secret123", "127.0.0.1").accessToken()).isNotBlank();
    }
}
