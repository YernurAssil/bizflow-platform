package kz.bizflow.common.security;

import java.util.List;

/**
 * Аутентифицированный пользователь, восстановленный из JWT.
 *
 * @param id          идентификатор пользователя (для сервисного токена — 0)
 * @param username    логин
 * @param fullName    ФИО
 * @param roles       роли (ADMIN, MANAGER, EMPLOYEE, ACCOUNTANT, SYSTEM)
 * @param permissions разрешения (CLIENT_READ, ORDER_WRITE ...)
 */
public record AuthUser(Long id, String username, String fullName, List<String> roles, List<String> permissions) {

    public boolean hasRole(String role) {
        return roles != null && roles.contains(role);
    }

    public boolean isSystem() {
        return hasRole(Roles.SYSTEM);
    }
}
