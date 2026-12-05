package kz.bizflow.workflow.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.bizflow.common.security.AuthUser;
import kz.bizflow.common.security.Roles;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.common.web.PageResponse;
import kz.bizflow.workflow.domain.ProcessDefinition;
import kz.bizflow.workflow.domain.ProcessInstance;
import kz.bizflow.workflow.domain.ProcessTask;
import kz.bizflow.workflow.engine.WorkflowEngine;
import kz.bizflow.workflow.repository.ExecutionLogRepository;
import kz.bizflow.workflow.repository.ProcessDefinitionRepository;
import kz.bizflow.workflow.repository.ProcessInstanceRepository;
import kz.bizflow.workflow.repository.ProcessTaskRepository;
import kz.bizflow.workflow.web.WorkflowDtos.InstanceDetailsDto;
import kz.bizflow.workflow.web.WorkflowDtos.InstanceDto;
import kz.bizflow.workflow.web.WorkflowDtos.LogDto;
import kz.bizflow.workflow.web.WorkflowDtos.TaskDecisionRequest;
import kz.bizflow.workflow.web.WorkflowDtos.TaskDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Мониторинг экземпляров процессов и «Мои задачи» (входящие согласования). */
@RestController
@Tag(name = "Экземпляры процессов и задачи")
public class ProcessController {

    private final ProcessInstanceRepository instances;
    private final ProcessDefinitionRepository definitions;
    private final ProcessTaskRepository tasks;
    private final ExecutionLogRepository logs;
    private final WorkflowEngine engine;
    private final ObjectMapper mapper;

    public ProcessController(ProcessInstanceRepository instances, ProcessDefinitionRepository definitions,
                             ProcessTaskRepository tasks, ExecutionLogRepository logs, WorkflowEngine engine,
                             ObjectMapper mapper) {
        this.instances = instances;
        this.definitions = definitions;
        this.tasks = tasks;
        this.logs = logs;
        this.engine = engine;
        this.mapper = mapper;
    }

    @GetMapping("/api/process-instances")
    @PreAuthorize("hasAuthority('WORKFLOW_READ')")
    @Transactional(readOnly = true)
    public PageResponse<InstanceDto> list(@RequestParam(required = false) ProcessInstance.Status status,
                                          @RequestParam(required = false) Long definitionId,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "30") int size) {
        PageRequest pr = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "startedAt"));
        Page<ProcessInstance> result = status != null ? instances.findByStatus(status, pr)
                : definitionId != null ? instances.findByDefinitionId(definitionId, pr) : instances.findAll(pr);
        Map<Long, String> names = definitions.findAll().stream()
                .collect(Collectors.toMap(ProcessDefinition::getId, ProcessDefinition::getName));
        return PageResponse.of(result, i -> toDto(i, names.get(i.getDefinitionId())));
    }

    @GetMapping("/api/process-instances/stats")
    @PreAuthorize("hasAuthority('WORKFLOW_READ')")
    @Transactional(readOnly = true)
    public Map<ProcessInstance.Status, Long> stats() {
        Map<ProcessInstance.Status, Long> result = new EnumMap<>(ProcessInstance.Status.class);
        for (ProcessInstance.Status s : ProcessInstance.Status.values()) {
            result.put(s, 0L);
        }
        instances.countByStatus().forEach(r -> result.put((ProcessInstance.Status) r[0], ((Number) r[1]).longValue()));
        return result;
    }

    @GetMapping("/api/process-instances/{id}")
    @PreAuthorize("hasAuthority('WORKFLOW_READ')")
    @Transactional(readOnly = true)
    public InstanceDetailsDto details(@PathVariable Long id) {
        ProcessInstance inst = instances.findById(id).orElseThrow(() -> ApiException.notFound("Экземпляр процесса", id));
        String name = definitions.findById(inst.getDefinitionId()).map(ProcessDefinition::getName).orElse(null);
        try {
            return new InstanceDetailsDto(toDto(inst, name), mapper.readTree(inst.getDefinitionSnapshot()),
                    logs.findByInstanceIdOrderByIdAsc(id).stream().map(LogDto::from).toList(),
                    tasks.findByInstanceIdOrderByCreatedAtAsc(id).stream()
                            .map(t -> TaskDto.from(t, inst.getBusinessKey())).toList());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    @PostMapping("/api/process-instances/{id}/cancel")
    @PreAuthorize("hasAuthority('WORKFLOW_ADMIN')")
    public InstanceDto cancel(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        ProcessInstance inst = engine.cancel(id, "вручную, " + user.username());
        return toDto(inst, null);
    }

    @Operation(summary = "Мои задачи: открытые задачи для ролей текущего пользователя")
    @GetMapping("/api/tasks")
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public List<TaskDto> myTasks(@AuthenticationPrincipal AuthUser user,
                                 @RequestParam(defaultValue = "OPEN") ProcessTask.Status status) {
        List<ProcessTask> list = user.hasRole(Roles.ADMIN)
                ? tasks.findByStatusOrderByCreatedAtAsc(status)
                : tasks.findByStatusAndAssigneeRoleInOrderByCreatedAtAsc(status, user.roles());
        Map<Long, String> keys = instances.findAllById(list.stream().map(ProcessTask::getInstanceId).distinct().toList())
                .stream().filter(i -> i.getBusinessKey() != null)
                .collect(Collectors.toMap(ProcessInstance::getId, ProcessInstance::getBusinessKey));
        return list.stream().map(t -> TaskDto.from(t, keys.get(t.getInstanceId()))).toList();
    }

    @Operation(summary = "Решение по задаче: APPROVED / REJECTED (согласование) или DONE (задача)")
    @PostMapping("/api/tasks/{id}/complete")
    @PreAuthorize("isAuthenticated()")
    public InstanceDto complete(@PathVariable Long id, @Valid @RequestBody TaskDecisionRequest req,
                                @AuthenticationPrincipal AuthUser user) {
        ProcessInstance inst = engine.completeTask(id, req.decision(), req.comment(), user);
        return toDto(inst, null);
    }

    private static InstanceDto toDto(ProcessInstance i, String name) {
        return new InstanceDto(i.getId(), i.getDefinitionId(), name, i.getDefinitionRevision(), i.getStatus(),
                i.getBusinessKey(), i.getCurrentNodeId(), i.getError(), i.getStartedAt(), i.getFinishedAt(),
                i.getWakeAt(), i.getContext());
    }
}
