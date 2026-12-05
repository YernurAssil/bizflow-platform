package kz.bizflow.auth.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import kz.bizflow.auth.service.AuthService;
import kz.bizflow.auth.web.AuthDtos.ChangePasswordRequest;
import kz.bizflow.auth.web.AuthDtos.LoginRequest;
import kz.bizflow.auth.web.AuthDtos.RefreshRequest;
import kz.bizflow.auth.web.AuthDtos.TokenResponse;
import kz.bizflow.auth.web.AuthDtos.UserDto;
import kz.bizflow.common.security.AuthUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Аутентификация")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "Вход по логину и паролю, выдача JWT")
    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        return authService.login(req.username(), req.password(), clientIp(http));
    }

    @Operation(summary = "Обновление access-токена по refresh-токену")
    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest req, HttpServletRequest http) {
        return authService.refresh(req.refreshToken(), clientIp(http));
    }

    @Operation(summary = "Профиль текущего пользователя")
    @GetMapping("/me")
    public UserDto me(@AuthenticationPrincipal AuthUser user) {
        return authService.me(user.id());
    }

    @Operation(summary = "Смена собственного пароля")
    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal AuthUser user,
                                               @Valid @RequestBody ChangePasswordRequest req) {
        authService.changePassword(user.id(), req.currentPassword(), req.newPassword());
        return ResponseEntity.noContent().build();
    }

    private static String clientIp(HttpServletRequest req) {
        String forwarded = req.getHeader("X-Forwarded-For");
        return forwarded != null ? forwarded.split(",")[0].trim() : req.getRemoteAddr();
    }
}
