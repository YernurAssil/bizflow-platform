package kz.bizflow.auth.service;

import kz.bizflow.common.web.ApiException;
import org.springframework.stereotype.Component;

/**
 * Политика сложности паролей: не менее 8 символов, буквы в разных регистрах и цифры,
 * пароль не должен совпадать с логином.
 */
@Component
public class PasswordPolicy {

    public void validate(String username, String password) {
        if (password == null || password.length() < 8) {
            throw ApiException.business("WEAK_PASSWORD", "Пароль должен содержать не менее 8 символов");
        }
        if (password.length() > 100) {
            throw ApiException.business("WEAK_PASSWORD", "Пароль слишком длинный");
        }
        boolean upper = password.chars().anyMatch(Character::isUpperCase);
        boolean lower = password.chars().anyMatch(Character::isLowerCase);
        boolean digit = password.chars().anyMatch(Character::isDigit);
        if (!(upper && lower && digit)) {
            throw ApiException.business("WEAK_PASSWORD",
                    "Пароль должен содержать заглавные и строчные буквы, а также цифры");
        }
        if (username != null && password.toLowerCase().contains(username.toLowerCase())) {
            throw ApiException.business("WEAK_PASSWORD", "Пароль не должен содержать логин");
        }
    }
}
