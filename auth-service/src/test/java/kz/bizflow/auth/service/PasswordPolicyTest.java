package kz.bizflow.auth.service;

import kz.bizflow.common.web.ApiException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordPolicyTest {

    private final PasswordPolicy policy = new PasswordPolicy();

    @ParameterizedTest
    @ValueSource(strings = {"short1A", "alllowercase1", "ALLUPPERCASE1", "NoDigitsHere", "Ivanov2025ivanov"})
    void rejectsWeakPasswords(String password) {
        assertThatThrownBy(() -> policy.validate("ivanov", password)).isInstanceOf(ApiException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Str0ngPass", "Qazaqstan2025", "Bizflow!9x"})
    void acceptsStrongPasswords(String password) {
        assertThatCode(() -> policy.validate("ivanov", password)).doesNotThrowAnyException();
    }
}
