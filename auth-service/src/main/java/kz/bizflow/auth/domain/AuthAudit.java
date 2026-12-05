package kz.bizflow.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Журнал событий аутентификации (для расследования инцидентов, OWASP A09). */
@Entity
@Table(name = "auth_audit")
public class AuthAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String username;
    private String event;
    @Column(name = "ip_address")
    private String ipAddress;
    private String details;
    @Column(name = "created_at")
    private Instant createdAt = Instant.now();

    protected AuthAudit() {
    }

    public AuthAudit(String username, String event, String ipAddress, String details) {
        this.username = username;
        this.event = event;
        this.ipAddress = ipAddress;
        this.details = details;
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getEvent() { return event; }
    public String getIpAddress() { return ipAddress; }
    public String getDetails() { return details; }
    public Instant getCreatedAt() { return createdAt; }
}
