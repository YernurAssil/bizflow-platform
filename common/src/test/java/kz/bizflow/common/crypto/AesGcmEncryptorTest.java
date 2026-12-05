package kz.bizflow.common.crypto;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AesGcmEncryptorTest {

    private static final String KEY = Base64.getEncoder().encodeToString("k".repeat(32).getBytes());

    @Test
    void encryptDecryptRoundTrip() {
        AesGcmEncryptor enc = new AesGcmEncryptor(KEY);
        String cipher = enc.encrypt("870101300123");
        assertThat(cipher).startsWith("enc:v1:").doesNotContain("870101300123");
        assertThat(enc.decrypt(cipher)).isEqualTo("870101300123");
    }

    @Test
    void sameValueProducesDifferentCiphertexts() {
        AesGcmEncryptor enc = new AesGcmEncryptor(KEY);
        assertThat(enc.encrypt("+77011234567")).isNotEqualTo(enc.encrypt("+77011234567"));
    }

    @Test
    void tamperedCiphertextIsRejected() {
        AesGcmEncryptor enc = new AesGcmEncryptor(KEY);
        String cipher = enc.encrypt("secret");
        int pos = cipher.length() / 2;
        char c = cipher.charAt(pos);
        String tampered = cipher.substring(0, pos) + (c == 'A' ? 'B' : 'A') + cipher.substring(pos + 1);
        assertThatThrownBy(() -> enc.decrypt(tampered)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void legacyPlainValuesAreReturnedAsIs() {
        assertThat(new AesGcmEncryptor(KEY).decrypt("plain")).isEqualTo("plain");
    }

    @Test
    void rejectsShortKey() {
        assertThatThrownBy(() -> new AesGcmEncryptor(Base64.getEncoder().encodeToString("short".getBytes())))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
