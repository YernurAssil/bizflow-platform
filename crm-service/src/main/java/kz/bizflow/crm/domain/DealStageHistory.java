package kz.bizflow.crm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** История переходов сделки между этапами — основа для расчёта конверсии воронки. */
@Entity
@Table(name = "deal_stage_history")
public class DealStageHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "deal_id", nullable = false)
    private Long dealId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_stage")
    private Deal.Stage fromStage;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_stage", nullable = false)
    private Deal.Stage toStage;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt = Instant.now();

    @Column(name = "changed_by")
    private String changedBy;

    protected DealStageHistory() {
    }

    public DealStageHistory(Long dealId, Deal.Stage fromStage, Deal.Stage toStage, String changedBy) {
        this.dealId = dealId;
        this.fromStage = fromStage;
        this.toStage = toStage;
        this.changedBy = changedBy;
    }

    public Long getId() { return id; }
    public Long getDealId() { return dealId; }
    public Deal.Stage getFromStage() { return fromStage; }
    public Deal.Stage getToStage() { return toStage; }
    public Instant getChangedAt() { return changedAt; }
    public String getChangedBy() { return changedBy; }
}
