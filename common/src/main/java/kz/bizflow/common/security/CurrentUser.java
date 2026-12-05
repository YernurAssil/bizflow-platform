package kz.bizflow.common.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/** Утилита доступа к текущему пользователю. */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static Optional<AuthUser> get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthUser user) {
            return Optional.of(user);
        }
        return Optional.empty();
    }

    public static String username() {
        return get().map(AuthUser::username).orElse("system");
    }

    public static Long id() {
        return get().map(AuthUser::id).orElse(null);
    }
}
