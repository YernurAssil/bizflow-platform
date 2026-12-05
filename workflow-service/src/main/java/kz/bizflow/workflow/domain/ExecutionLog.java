package kz.bizflow.workflow.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Журнал исполнения экземпляра процесса (трассировка пройденных узлов). */
@Entity
@Table(name = "execution_log")
public class ExecutionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "instance_id", nullable = false)
    private Long instanceId;

    @Column(name = "node_id")
    private String nodeId;

    @Column(name = "node_type")
    private String nodeType;

    @Column(nullable = false)
    private String level;

    @Column(nullable = false)
    private String message;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected ExecutionLog() {
    }

    public ExecutionLog(Long instanceId, String nodeId, String nodeType, String level, String message) {
        this.instanceId = instanceId;
        this.nodeId = nodeId;
        this.nodeType = nodeType;
        this.level = level;
        this.message = message.length() > 2000 ? message.substring(0, 2000) : message;
    }

    public Long getId() { return id; }
    public Long getInstanceId() { return instanceId; }
    public String getNodeId() { return nodeId; }
    public String getNodeType() { return nodeType; }
    public String getLevel() { return level; }
    public String getMessage() { return message; }
    public Instant getCreatedAt() { return createdAt; }
}
