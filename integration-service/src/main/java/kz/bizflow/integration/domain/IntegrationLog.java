package kz.bizflow.integration.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Запись журнала обмена с внешними сервисами (для панели мониторинга интеграций). */
@Entity
@Table(name = "integration_log")
public class IntegrationLog {

    public enum Status { SUCCESS, FAILED, SIMULATED, SKIPPED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "connector_type", nullable = false)
    private String connectorType;

    @Column(nullable = false)
    private String direction;

    @Column(nullable = false)
    private String operation;

    @Column(nullable = false)
    private String status;

    private String reference;
    private String request;
    private String response;
    private String error;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected IntegrationLog() {
    }

    public IntegrationLog(String connectorType, String direction, String operation, Status status, String reference,
                          String request, String response, String error, Long durationMs) {
        this.connectorType = connectorType;
        this.direction = direction;
        this.operation = operation;
        this.status = status.name();
        this.reference = cut(reference, 100);
        this.request = cut(request, 4000);
        this.response = cut(response, 4000);
        this.error = cut(error, 1000);
        this.durationMs = durationMs;
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    public Long getId() { return id; }
    public String getConnectorType() { return connectorType; }
    public String getDirection() { return direction; }
    public String getOperation() { return operation; }
    public String getStatus() { return status; }
    public String getReference() { return reference; }
    public String getRequest() { return request; }
    public String getResponse() { return response; }
    public String getError() { return error; }
    public Long getDurationMs() { return durationMs; }
    public Instant getCreatedAt() { return createdAt; }
}
