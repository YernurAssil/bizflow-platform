package kz.bizflow.crm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import kz.bizflow.common.jpa.BaseEntity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Сделка в воронке продаж. */
@Entity
@Table(name = "deals")
public class Deal extends BaseEntity {

    /** Этапы воронки и вероятность закрытия по умолчанию. */
    public enum Stage {
        NEW(10), QUALIFIED(25), PROPOSAL(50), NEGOTIATION(75), WON(100), LOST(0);

        private final int defaultProbability;

        Stage(int defaultProbability) {
            this.defaultProbability = defaultProbability;
        }

        public int defaultProbability() {
            return defaultProbability;
        }

        public boolean isClosed() {
            return this == WON || this == LOST;
        }
    }

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Stage stage = Stage.NEW;

    private int probability = Stage.NEW.defaultProbability();

    @Column(name = "expected_close_date")
    private LocalDate expectedCloseDate;

    @Column(name = "owner_username")
    private String ownerUsername;

    @Column(name = "lost_reason")
    private String lostReason;

    @Column(name = "closed_at")
    private Instant closedAt;

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public Stage getStage() { return stage; }
    public void setStage(Stage stage) { this.stage = stage; }
    public int getProbability() { return probability; }
    public void setProbability(int probability) { this.probability = probability; }
    public LocalDate getExpectedCloseDate() { return expectedCloseDate; }
    public void setExpectedCloseDate(LocalDate expectedCloseDate) { this.expectedCloseDate = expectedCloseDate; }
    public String getOwnerUsername() { return ownerUsername; }
    public void setOwnerUsername(String ownerUsername) { this.ownerUsername = ownerUsername; }
    public String getLostReason() { return lostReason; }
    public void setLostReason(String lostReason) { this.lostReason = lostReason; }
    public Instant getClosedAt() { return closedAt; }
    public void setClosedAt(Instant closedAt) { this.closedAt = closedAt; }
}
