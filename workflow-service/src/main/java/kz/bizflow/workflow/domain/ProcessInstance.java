package kz.bizflow.workflow.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import kz.bizflow.common.jpa.BaseEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** Экземпляр (запуск) бизнес-процесса с собственным контекстом переменных. */
@Entity
@Table(name = "process_instances")
public class ProcessInstance extends BaseEntity {

    public enum Status { RUNNING, WAITING, COMPLETED, FAILED, CANCELLED }

    @Column(name = "definition_id", nullable = false)
    private Long definitionId;

    @Column(name = "definition_revision", nullable = false)
    private int definitionRevision;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "definition_snapshot", nullable = false, columnDefinition = "jsonb")
    private String definitionSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.RUNNING;

    @Column(name = "business_key")
    private String businessKey;

    @Column(name = "trigger_event_id")
    private String triggerEventId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> context = new HashMap<>();

    @Column(name = "current_node_id")
    private String currentNodeId;

    @Column(name = "wake_at")
    private Instant wakeAt;

    private String error;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "finished_at")
    private Instant finishedAt;

    public boolean isFinished() {
        return status == Status.COMPLETED || status == Status.FAILED || status == Status.CANCELLED;
    }

    public Long getDefinitionId() { return definitionId; }
    public void setDefinitionId(Long definitionId) { this.definitionId = definitionId; }
    public int getDefinitionRevision() { return definitionRevision; }
    public void setDefinitionRevision(int definitionRevision) { this.definitionRevision = definitionRevision; }
    public String getDefinitionSnapshot() { return definitionSnapshot; }
    public void setDefinitionSnapshot(String definitionSnapshot) { this.definitionSnapshot = definitionSnapshot; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public String getBusinessKey() { return businessKey; }
    public void setBusinessKey(String businessKey) { this.businessKey = businessKey; }
    public String getTriggerEventId() { return triggerEventId; }
    public void setTriggerEventId(String triggerEventId) { this.triggerEventId = triggerEventId; }
    public Map<String, Object> getContext() { return context; }
    public void setContext(Map<String, Object> context) { this.context = context; }
    public String getCurrentNodeId() { return currentNodeId; }
    public void setCurrentNodeId(String currentNodeId) { this.currentNodeId = currentNodeId; }
    public Instant getWakeAt() { return wakeAt; }
    public void setWakeAt(Instant wakeAt) { this.wakeAt = wakeAt; }
    public String getError() { return error; }
    public void setError(String error) { this.error = error; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public void setFinishedAt(Instant finishedAt) { this.finishedAt = finishedAt; }
}
