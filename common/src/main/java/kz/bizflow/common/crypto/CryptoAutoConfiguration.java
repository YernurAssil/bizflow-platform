package kz.bizflow.common.crypto;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/** Включает шифрование полей, если задан ключ bizflow.crypto.key (переменная DATA_ENCRYPTION_KEY). */
@AutoConfiguration
@ConditionalOnProperty(prefix = "bizflow.crypto", name = "key")
public class CryptoAutoConfiguration {

    @Bean
    public AesGcmEncryptor aesGcmEncryptor(@Value("${bizflow.crypto.key}") String key) {
        AesGcmEncryptor encryptor = new AesGcmEncryptor(key);
        EncryptedStringConverter.init(encryptor);
        return encryptor;
    }
}
