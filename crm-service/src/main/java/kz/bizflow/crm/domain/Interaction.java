package kz.bizflow.crm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import kz.bizflow.common.jpa.BaseEntity;

import java.time.Instant;

/** Запись истории взаимодействия с клиентом (звонок, встреча, письмо, заметка). */
@Entity
@Table(name = "interactions")
public class Interaction extends BaseEntity {

    public enum Type { CALL, MEETING, EMAIL, MESSAGE, NOTE }

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Type type;

    @Column(nullable = false)
    private String subject;

    private String content;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }
    public Type getType() { return type; }
    public void setType(Type type) { this.type = type; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public Instant getOccurredAt() { return occurredAt; }
    public void setOccurredAt(Instant occurredAt) { this.occurredAt = occurredAt; }
}
