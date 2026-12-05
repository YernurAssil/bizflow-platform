package kz.bizflow.workflow.web;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import kz.bizflow.workflow.domain.ExecutionLog;
import kz.bizflow.workflow.domain.ProcessInstance;
import kz.bizflow.workflow.domain.ProcessTask;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class WorkflowDtos {

    private WorkflowDtos() {
    }

    public record DefinitionRequest(@NotBlank @Size(max = 50) @Pattern(regexp = "^[A-Z0-9_]+$",
                                            message = "Код: заглавные латинские буквы, цифры, _") String code,
                                    @NotBlank @Size(max = 200) String name,
                                    @Size(max = 1000) String description,
                                    @NotBlank String triggerEvent,
                                    boolean active,
                                    @NotNull JsonNode definition) {
    }

    public record DefinitionDto(Long id, String code, String name, String description, String triggerEvent,
                                boolean active, int revision, JsonNode definition, Instant updatedAt,
                                String updatedBy) {
    }

    public record ValidateRequest(@NotNull JsonNode definition) {
    }

    public record SimulateRequest(@NotNull JsonNode definition, Map<String, Object> variables,
                                  String approvalDecision) {
    }

    public record StartRequest(Map<String, Object> variables) {
    }

    public record TaskDecisionRequest(@NotNull ProcessTask.Status decision, @Size(max = 1000) String comment) {
    }

    public record InstanceDto(Long id, Long definitionId, String definitionName, int definitionRevision,
                              ProcessInstance.Status status, String businessKey, String currentNodeId,
                              String error, Instant startedAt, Instant finishedAt, Instant wakeAt,
                              Map<String, Object> context) {
    }

    public record InstanceDetailsDto(InstanceDto instance, JsonNode definition, List<LogDto> log,
                                     List<TaskDto> tasks) {
    }

    public record LogDto(Long id, String nodeId, String nodeType, String level, String message, Instant createdAt) {
        public static LogDto from(ExecutionLog l) {
            return new LogDto(l.getId(), l.getNodeId(), l.getNodeType(), l.getLevel(), l.getMessage(), l.getCreatedAt());
        }
    }

    public record TaskDto(Long id, Long instanceId, String nodeId, ProcessTask.Type type, String title,
                          String description, String assigneeRole, String assigneeUsername, ProcessTask.Status status,
                          Instant dueAt, boolean overdue, String decidedBy, Instant decidedAt, String decisionComment,
                          Instant createdAt, String businessKey) {
        public static TaskDto from(ProcessTask t, String businessKey) {
            return new TaskDto(t.getId(), t.getInstanceId(), t.getNodeId(), t.getType(), t.getTitle(),
                    t.getDescription(), t.getAssigneeRole(), t.getAssigneeUsername(), t.getStatus(), t.getDueAt(),
                    t.getStatus() == ProcessTask.Status.OPEN && t.getDueAt() != null && t.getDueAt().isBefore(Instant.now()),
                    t.getDecidedBy(), t.getDecidedAt(), t.getDecisionComment(), t.getCreatedAt(), businessKey);
        }
    }

    /** Справочник для палитры визуального конструктора. */
    public record CatalogDto(List<TriggerInfo> triggers, List<Item> nodeTypes, List<Item> actions,
                             List<Item> operators, List<Item> channels, List<String> roles,
                             List<Item> orderStatuses) {
    }

    public record TriggerInfo(String code, String name, List<String> fields) {
    }

    public record Item(String code, String name) {
    }
}
