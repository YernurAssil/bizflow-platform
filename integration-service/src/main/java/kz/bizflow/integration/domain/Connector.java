package kz.bizflow.integration.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import kz.bizflow.common.crypto.EncryptedStringConverter;
import kz.bizflow.common.jpa.BaseEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** Подключение к внешнему сервису: несекретные настройки в JSONB, секрет — в зашифрованном поле. */
@Entity
@Table(name = "connectors")
public class Connector extends BaseEntity {

    public enum Type { EMAIL, TELEGRAM, WEBHOOK, SMS, ONLINE_KASSA, MARKETPLACE }

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, unique = true)
    private Type type;

    @Column(nullable = false)
    private String name;

    private boolean enabled;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> settings = new HashMap<>();

    @Convert(converter = EncryptedStringConverter.class)
    private String secret;

    @Column(name = "last_status")
    private String lastStatus;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    public String setting(String key) {
        Object v = settings.get(key);
        return v == null ? null : String.valueOf(v);
    }

    public boolean hasSecret() {
        return secret != null && !secret.isBlank();
    }

    public Type getType() { return type; }
    public void setType(Type type) { this.type = type; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public Map<String, Object> getSettings() { return settings; }
    public void setSettings(Map<String, Object> settings) { this.settings = settings; }
    public String getSecret() { return secret; }
    public void setSecret(String secret) { this.secret = secret; }
    public String getLastStatus() { return lastStatus; }
    public void setLastStatus(String lastStatus) { this.lastStatus = lastStatus; }
    public Instant getLastUsedAt() { return lastUsedAt; }
    public void setLastUsedAt(Instant lastUsedAt) { this.lastUsedAt = lastUsedAt; }
}
