package kz.bizflow.common.crypto;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * JPA-конвертер: прозрачно шифрует строковое поле при записи в БД и расшифровывает при чтении.
 * Использование: {@code @Convert(converter = EncryptedStringConverter.class) private String iin;}
 */
@Converter
public class EncryptedStringConverter implements AttributeConverter<String, String> {

    private static volatile AesGcmEncryptor encryptor;

    static void init(AesGcmEncryptor instance) {
        encryptor = instance;
    }

    @Override
    public String convertToDatabaseColumn(String attribute) {
        return encryptor == null ? attribute : encryptor.encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        return encryptor == null ? dbData : encryptor.decrypt(dbData);
    }
}
