package kz.bizflow.auth.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import kz.bizflow.auth.domain.Role;
import kz.bizflow.auth.domain.User;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/** DTO auth-service. */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(@NotBlank @Size(max = 50) String username,
                               @NotBlank @Size(max = 100) String password) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank String newPassword) {
    }

    public record TokenResponse(String accessToken, String refreshToken, long expiresInSeconds, UserDto user) {
    }

    public record UserDto(Long id, String username, String fullName, String email, String position, boolean active,
                          boolean locked, Instant lastLoginAt, List<String> roles, List<String> permissions) {
        public static UserDto from(User u) {
            return new UserDto(u.getId(), u.getUsername(), u.getFullName(), u.getEmail(), u.getPosition(),
                    u.isActive(), u.isLocked(), u.getLastLoginAt(), u.roleCodes(), u.permissionCodes());
        }
    }

    public record CreateUserRequest(
            @NotBlank @Size(min = 3, max = 50) @Pattern(regexp = "^[a-zA-Z0-9._-]+$",
                    message = "Логин: латинские буквы, цифры и . _ -") String username,
            @NotBlank String password,
            @NotBlank @Size(max = 150) String fullName,
            @Email String email,
            @Size(max = 100) String position,
            @NotEmpty Set<String> roles) {
    }

    public record UpdateUserRequest(@NotBlank @Size(max = 150) String fullName,
                                    @Email String email,
                                    @Size(max = 100) String position,
                                    @NotEmpty Set<String> roles,
                                    boolean active) {
    }

    public record ResetPasswordRequest(@NotBlank String newPassword) {
    }

    public record RoleDto(Long id, String code, String name, String description, List<String> permissions) {
        public static RoleDto from(Role r) {
            return new RoleDto(r.getId(), r.getCode(), r.getName(), r.getDescription(),
                    r.getPermissions().stream().sorted().toList());
        }
    }

    public record UpdateRolePermissionsRequest(@NotEmpty Set<String> permissions) {
    }
}
