package kz.bizflow.workflow.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.bizflow.common.security.AuthUser;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.workflow.domain.ProcessDefinition;
import kz.bizflow.workflow.engine.GraphValidator;
import kz.bizflow.workflow.engine.WorkflowEngine;
import kz.bizflow.workflow.model.ProcessGraph;
import kz.bizflow.workflow.repository.ProcessDefinitionRepository;
import kz.bizflow.workflow.web.WorkflowDtos.CatalogDto;
import kz.bizflow.workflow.web.WorkflowDtos.DefinitionDto;
import kz.bizflow.workflow.web.WorkflowDtos.DefinitionRequest;
import kz.bizflow.workflow.web.WorkflowDtos.SimulateRequest;
import kz.bizflow.workflow.web.WorkflowDtos.StartRequest;
import kz.bizflow.workflow.web.WorkflowDtos.ValidateRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** API визуального конструктора бизнес-процессов. */
@RestController
@RequestMapping("/api/workflows")
@Tag(name = "Конструктор бизнес-процессов")
public class WorkflowController {

    private final ProcessDefinitionRepository definitions;
    private final GraphValidator validator;
    private final WorkflowEngine engine;
    private final ObjectMapper mapper;

    public WorkflowController(ProcessDefinitionRepository definitions, GraphValidator validator, WorkflowEngine engine,
                              ObjectMapper mapper) {
        this.definitions = definitions;
        this.validator = validator;
        this.engine = engine;
        this.mapper = mapper;
    }

    @Operation(summary = "Справочник для палитры конструктора: триггеры, узлы, действия, операторы")
    @GetMapping("/catalog")
    @PreAuthorize("hasAuthority('WORKFLOW_READ')")
    public CatalogDto catalog() {
        return WorkflowCatalog.CATALOG;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('WORKFLOW_READ')")
    @Transactional(readOnly = true)
    public List<DefinitionDto> list() {
        return definitions.findAllByOrderByNameAsc().stream().map(this::toDto).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('WORKFLOW_READ')")
    @Transactional(readOnly = true)
    public DefinitionDto get(@PathVariable Long id) {
        return toDto(find(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('WORKFLOW_ADMIN')")
    @Transactional
    public DefinitionDto create(@Valid @RequestBody DefinitionRequest req) {
        if (definitions.existsByCodeIgnoreCase(req.code())) {
            throw ApiException.conflict("DUPLICATE_CODE", "Процесс с кодом " + req.code() + " уже существует");
        }
        ProcessDefinition def = new ProcessDefinition();
        def.setCode(req.code());
        apply(def, req);
        return toDto(definitions.save(def));
    }

    /** Сохранение изменений графа увеличивает номер редакции; запущенные экземпляры продолжают работу по своему снимку. */
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('WORKFLOW_ADMIN')")
    @Transactional
    public DefinitionDto update(@PathVariable Long id, @Valid @RequestBody DefinitionRequest req) {
        ProcessDefinition def = find(id);
        String before = def.getDefinition();
        apply(def, req);
        if (!jsonEquals(before, def.getDefinition())) {
            def.setRevision(def.getRevision() + 1);
        }
        return toDto(def);
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('WORKFLOW_ADMIN')")
    @Transactional
    public DefinitionDto activate(@PathVariable Long id) {
        ProcessDefinition def = find(id);
        GraphValidator.Result result = validator.validate(engine.parse(def.getDefinition()));
        if (!result.valid()) {
            throw ApiException.business("INVALID_PROCESS", "Процесс содержит ошибки: " + String.join("; ", result.errors()));
        }
        def.setActive(true);
        return toDto(def);
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('WORKFLOW_ADMIN')")
    @Transactional
    public DefinitionDto deactivate(@PathVariable Long id) {
        ProcessDefinition def = find(id);
        def.setActive(false);
        return toDto(def);
    }

    @Operation(summary = "Проверка модели процесса (ошибки и предупреждения)")
    @PostMapping("/validate")
    @PreAuthorize("hasAuthority('WORKFLOW_READ')")
    public GraphValidator.Result validate(@Valid @RequestBody ValidateRequest req) {
        return validator.validate(toGraph(req.definition()));
    }

    @Operation(summary = "Пробный прогон процесса на тестовых данных без побочных эффектов")
    @PostMapping("/simulate")
    @PreAuthorize("hasAuthority('WORKFLOW_READ')")
    public List<WorkflowEngine.SimulationStep> simulate(@Valid @RequestBody SimulateRequest req) {
        return engine.simulate(toGraph(req.definition()), req.variables() == null ? Map.of() : req.variables(),
                req.approvalDecision());
    }

    @Operation(summary = "Ручной запуск экземпляра процесса")
    @PostMapping("/{id}/start")
    @PreAuthorize("hasAuthority('WORKFLOW_ADMIN')")
    public Map<String, Object> start(@PathVariable Long id, @RequestBody StartRequest req,
                                     @AuthenticationPrincipal AuthUser user) {
        var inst = engine.startManual(id, req.variables() == null ? Map.of() : req.variables(), user.username());
        return Map.of("instanceId", inst.getId(), "status", inst.getStatus().name());
    }

    private void apply(ProcessDefinition def, DefinitionRequest req) {
        ProcessGraph graph = toGraph(req.definition());
        GraphValidator.Result result = validator.validate(graph);
        if (req.active() && !result.valid()) {
            throw ApiException.business("INVALID_PROCESS",
                    "Нельзя активировать процесс с ошибками: " + String.join("; ", result.errors()));
        }
        def.setName(req.name());
        def.setDescription(req.description());
        def.setTriggerEvent(req.triggerEvent());
        def.setActive(req.active());
        try {
            def.setDefinition(mapper.writeValueAsString(graph));
        } catch (JsonProcessingException e) {
            throw ApiException.badRequest("Не удалось сохранить модель процесса");
        }
    }

    private ProcessGraph toGraph(JsonNode node) {
        try {
            return mapper.treeToValue(node, ProcessGraph.class);
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw ApiException.badRequest("Некорректная модель процесса: " + e.getMessage());
        }
    }

    private boolean jsonEquals(String a, String b) {
        try {
            return mapper.readTree(a).equals(mapper.readTree(b));
        } catch (JsonProcessingException e) {
            return false;
        }
    }

    private ProcessDefinition find(Long id) {
        return definitions.findById(id).orElseThrow(() -> ApiException.notFound("Процесс", id));
    }

    private DefinitionDto toDto(ProcessDefinition d) {
        try {
            return new DefinitionDto(d.getId(), d.getCode(), d.getName(), d.getDescription(), d.getTriggerEvent(),
                    d.isActive(), d.getRevision(), mapper.readTree(d.getDefinition()), d.getUpdatedAt(), d.getUpdatedBy());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
