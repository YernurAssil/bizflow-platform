package kz.bizflow.workflow.engine;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import kz.bizflow.common.events.DomainEvent;
import kz.bizflow.common.events.EventTypes;
import kz.bizflow.common.security.AuthUser;
import kz.bizflow.common.security.Roles;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.workflow.domain.ExecutionLog;
import kz.bizflow.workflow.domain.ProcessDefinition;
import kz.bizflow.workflow.domain.ProcessInstance;
import kz.bizflow.workflow.domain.ProcessTask;
import kz.bizflow.workflow.model.ProcessGraph;
import kz.bizflow.workflow.model.ProcessGraph.Node;
import kz.bizflow.workflow.repository.ExecutionLogRepository;
import kz.bizflow.workflow.repository.ProcessDefinitionRepository;
import kz.bizflow.workflow.repository.ProcessInstanceRepository;
import kz.bizflow.workflow.repository.ProcessTaskRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Движок исполнения бизнес-процессов (workflow engine).
 *
 * <p>Принцип работы: доменное событие (например, {@code order.created}) запускает все активные процессы
 * с соответствующим триггером. Экземпляр процесса проходит граф узел за узлом: условия выбирают ветку,
 * действия вызывают бизнес-сервисы, уведомления уходят в integration-service. На узлах «Согласование»,
 * «Задача» и «Задержка» экземпляр переходит в состояние WAITING и продолжает выполнение после решения
 * пользователя или по таймеру. Каждый шаг фиксируется в журнале исполнения.</p>
 *
 * <p>Экземпляр использует снимок графа на момент запуска, поэтому редактирование процесса
 * в конструкторе не влияет на уже запущенные экземпляры.</p>
 */
@Service
public class WorkflowEngine {

    private static final Logger log = LoggerFactory.getLogger(WorkflowEngine.class);
    private static final List<String> BUSINESS_KEYS = List.of("orderNumber", "requestNumber", "invoiceNumber",
            "purchaseOrderNumber", "sku", "clientName");

    private final ProcessDefinitionRepository definitions;
    private final ProcessInstanceRepository instances;
    private final ProcessTaskRepository tasks;
    private final ExecutionLogRepository logs;
    private final ConditionEvaluator conditions;
    private final ActionExecutor actions;
    private final TemplateRenderer templates;
    private final ObjectMapper mapper;
    private final TransactionTemplate tx;
    private final int maxSteps;

    public WorkflowEngine(ProcessDefinitionRepository definitions, ProcessInstanceRepository instances,
                          ProcessTaskRepository tasks, ExecutionLogRepository logs, ConditionEvaluator conditions,
                          ActionExecutor actions, TemplateRenderer templates, ObjectMapper mapper,
                          TransactionTemplate tx, @Value("${bizflow.workflow.max-steps:100}") int maxSteps) {
        this.definitions = definitions;
        this.instances = instances;
        this.tasks = tasks;
        this.logs = logs;
        this.conditions = conditions;
        this.actions = actions;
        this.templates = templates;
        this.mapper = mapper;
        this.tx = tx;
        this.maxSteps = maxSteps;
    }

    // =============================== запуск ===============================

    /**
     * Обработка доменного события: запуск всех активных процессов с данным триггером.
     * Каждый процесс запускается в отдельной транзакции — сбой одного не влияет на другие.
     */
    public List<Long> onEvent(DomainEvent event) {
        if (EventTypes.ORDER_CANCELLED.equals(event.type()) && event.payload().get("orderNumber") != null) {
            tx.executeWithoutResult(s -> cancelWaiting(String.valueOf(event.payload().get("orderNumber")),
                    "Заказ отменён"));
        }
        List<Long> started = new ArrayList<>();
        for (ProcessDefinition def : definitions.findByTriggerEventAndActiveTrue(event.type())) {
            try {
                Long id = tx.execute(s -> {
                    if (instances.existsByDefinitionIdAndTriggerEventId(def.getId(), event.id())) {
                        log.info("Событие {} уже обработано процессом {}", event.id(), def.getCode());
                        return null;
                    }
                    Map<String, Object> ctx = new HashMap<>(event.payload());
                    ctx.put("eventType", event.type());
                    ctx.put("eventActor", event.actor());
                    ctx.put("eventTime", event.occurredAt().toString());
                    return start(def, ctx, event.id()).getId();
                });
                if (id != null) {
                    started.add(id);
                }
            } catch (Exception e) {
                log.error("Ошибка запуска процесса {} по событию {}: {}", def.getCode(), event.type(), e.getMessage(), e);
            }
        }
        return started;
    }

    /** Ручной запуск процесса с заданными переменными (для триггера manual и отладки). */
    public ProcessInstance startManual(Long definitionId, Map<String, Object> variables, String actor) {
        return tx.execute(s -> {
            ProcessDefinition def = definitions.findById(definitionId)
                    .orElseThrow(() -> ApiException.notFound("Процесс", definitionId));
            Map<String, Object> ctx = new HashMap<>(variables);
            ctx.put("eventType", "manual");
            ctx.put("eventActor", actor);
            ctx.put("eventTime", Instant.now().toString());
            return start(def, ctx, null);
        });
    }

    /** Запуск экземпляра процесса (вызывается внутри транзакции). */
    public ProcessInstance start(ProcessDefinition def, Map<String, Object> context, String triggerEventId) {
        ProcessGraph graph = parse(def.getDefinition());
        Node trigger = graph.trigger().orElseThrow(() -> new IllegalStateException("В процессе нет узла «Старт»"));
        ProcessInstance inst = new ProcessInstance();
        inst.setDefinitionId(def.getId());
        inst.setDefinitionRevision(def.getRevision());
        inst.setDefinitionSnapshot(def.getDefinition());
        inst.setTriggerEventId(triggerEventId);
        inst.setContext(new HashMap<>(context));
        inst.setBusinessKey(BUSINESS_KEYS.stream().map(context::get).filter(Objects::nonNull).map(String::valueOf)
                .findFirst().orElse(null));
        instances.save(inst);
        write(inst, null, null, "INFO", "Запущен процесс «" + def.getName() + "» (ред. " + def.getRevision() + ")");
        runFrom(inst, graph, trigger.id());
        return instances.save(inst);
    }

    // =============================== исполнение ===============================

    private void runFrom(ProcessInstance inst, ProcessGraph g, String startNodeId) {
        Map<String, Object> ctx = new HashMap<>(inst.getContext());
        String current = startNodeId;
        int steps = 0;
        try {
            while (current != null) {
                if (++steps > maxSteps) {
                    fail(inst, ctx, null, "Превышено допустимое число шагов (" + maxSteps + "): вероятен цикл в графе");
                    return;
                }
                final String nodeId = current;
                Node node = g.node(nodeId).orElseThrow(() -> new IllegalStateException("Узел " + nodeId + " не найден"));
                inst.setCurrentNodeId(node.id());
                String label = null;
                switch (node.type()) {
                    case TRIGGER -> write(inst, node, "INFO", "Старт: " + ctx.getOrDefault("eventType", "ручной запуск"));
                    case CONDITION -> {
                        boolean result = conditions.evaluate(node.config(), ctx);
                        label = result ? "true" : "false";
                        write(inst, node, "INFO", "Условие «" + node.label() + "»: " + (result ? "да" : "нет"));
                    }
                    case ACTION -> {
                        try {
                            ActionExecutor.Outcome outcome = actions.execute(node, ctx);
                            ctx.putAll(outcome.variables());
                            write(inst, node, "INFO", outcome.message());
                        } catch (Exception e) {
                            if (Boolean.parseBoolean(node.str("continueOnError", "false"))) {
                                write(inst, node, "WARN", "Ошибка действия (продолжаем): " + e.getMessage());
                            } else {
                                fail(inst, ctx, node, "Ошибка действия «" + node.label() + "»: " + e.getMessage());
                                return;
                            }
                        }
                    }
                    case NOTIFY -> {
                        try {
                            write(inst, node, "INFO", actions.notify(node, ctx, inst.getId()).message());
                        } catch (Exception e) {
                            // недоставленное уведомление не должно останавливать бизнес-процесс
                            write(inst, node, "WARN", "Уведомление не отправлено: " + e.getMessage());
                        }
                    }
                    case APPROVAL, TASK -> {
                        createTask(inst, node, ctx);
                        waitHere(inst, ctx, null);
                        return;
                    }
                    case DELAY -> {
                        long minutes = Long.parseLong(node.str("minutes", "1"));
                        Instant wake = Instant.now().plus(Duration.ofMinutes(minutes));
                        write(inst, node, "INFO", "Ожидание " + minutes + " мин. (до " + wake + ")");
                        waitHere(inst, ctx, wake);
                        return;
                    }
                    case END -> {
                        complete(inst, ctx, node);
                        return;
                    }
                }
                current = g.next(node.id(), label).orElse(null);
                if (current == null) {
                    complete(inst, ctx, node);
                    return;
                }
            }
        } catch (Exception e) {
            fail(inst, ctx, null, "Сбой исполнения: " + e.getMessage());
        }
    }

    private void createTask(ProcessInstance inst, Node node, Map<String, Object> ctx) {
        ProcessTask t = new ProcessTask();
        t.setInstanceId(inst.getId());
        t.setNodeId(node.id());
        t.setType(node.type() == ProcessGraph.NodeType.APPROVAL ? ProcessTask.Type.APPROVAL : ProcessTask.Type.TASK);
        t.setTitle(templates.render(node.str("title", node.label()), ctx));
        t.setDescription(templates.render(node.str("description", ""), ctx));
        t.setAssigneeRole(node.str("role"));
        t.setAssigneeUsername(templates.render(node.str("assignee"), ctx));
        String dueHours = node.str("dueHours");
        if (dueHours != null && !dueHours.isBlank()) {
            t.setDueAt(Instant.now().plus(Duration.ofHours(Long.parseLong(dueHours))));
        }
        tasks.save(t);
        write(inst, node, "INFO", "Создана задача «" + t.getTitle() + "» для роли " + t.getAssigneeRole());
    }

    // =============================== продолжение ===============================

    /**
     * Решение пользователя по задаче. Проверяется, что пользователь обладает ролью исполнителя
     * (или является администратором). Решение и комментарий попадают в контекст процесса
     * и доступны последующим узлам ({{decision}}, {{decisionComment}}, {{decidedBy}}).
     */
    public ProcessInstance completeTask(Long taskId, ProcessTask.Status decision, String comment, AuthUser user) {
        return tx.execute(s -> {
            ProcessTask t = tasks.findById(taskId).orElseThrow(() -> ApiException.notFound("Задача", taskId));
            if (t.getStatus() != ProcessTask.Status.OPEN) {
                throw ApiException.conflict("TASK_CLOSED", "Задача уже выполнена или отменена");
            }
            boolean allowed = user.hasRole(Roles.ADMIN) || user.hasRole(t.getAssigneeRole())
                    || (t.getAssigneeUsername() != null && t.getAssigneeUsername().equals(user.username()));
            if (!allowed) {
                throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "NOT_ASSIGNEE",
                        "Задача назначена роли " + t.getAssigneeRole());
            }
            if (t.getType() == ProcessTask.Type.APPROVAL && decision != ProcessTask.Status.APPROVED
                    && decision != ProcessTask.Status.REJECTED) {
                throw ApiException.badRequest("Для согласования допустимы решения APPROVED или REJECTED");
            }
            if (t.getType() == ProcessTask.Type.TASK && decision != ProcessTask.Status.DONE) {
                throw ApiException.badRequest("Для задачи допустимо решение DONE");
            }
            if (decision == ProcessTask.Status.REJECTED && (comment == null || comment.isBlank())) {
                throw ApiException.business("COMMENT_REQUIRED", "При отклонении укажите причину");
            }
            t.setStatus(decision);
            t.setDecidedBy(user.username());
            t.setDecidedAt(Instant.now());
            t.setDecisionComment(comment);

            ProcessInstance inst = instances.findById(t.getInstanceId()).orElseThrow();
            if (inst.getStatus() != ProcessInstance.Status.WAITING) {
                throw ApiException.conflict("INSTANCE_NOT_WAITING", "Процесс не ожидает решения");
            }
            Map<String, Object> ctx = new HashMap<>(inst.getContext());
            ctx.put("decision", decision.name());
            ctx.put("decisionComment", comment == null ? "" : comment);
            ctx.put("decidedBy", user.fullName() != null ? user.fullName() : user.username());
            inst.setContext(ctx);
            inst.setStatus(ProcessInstance.Status.RUNNING);
            write(inst, null, null, "INFO", "Решение по задаче «" + t.getTitle() + "»: " + decision
                    + " (" + user.username() + ")" + (comment == null || comment.isBlank() ? "" : ": " + comment));
            String label = switch (decision) {
                case APPROVED -> "approved";
                case REJECTED -> "rejected";
                default -> "done";
            };
            continueAfter(inst, t.getNodeId(), label);
            return instances.save(inst);
        });
    }

    /** Пробуждение экземпляров, у которых истекло время ожидания узла «Задержка». */
    public void wakeUp(Long instanceId) {
        tx.executeWithoutResult(s -> {
            ProcessInstance inst = instances.findById(instanceId).orElseThrow();
            if (inst.getStatus() != ProcessInstance.Status.WAITING || inst.getWakeAt() == null) {
                return;
            }
            inst.setWakeAt(null);
            inst.setStatus(ProcessInstance.Status.RUNNING);
            write(inst, null, null, "INFO", "Задержка истекла, процесс продолжен");
            continueAfter(inst, inst.getCurrentNodeId(), null);
            instances.save(inst);
        });
    }

    private void continueAfter(ProcessInstance inst, String nodeId, String label) {
        ProcessGraph g = parse(inst.getDefinitionSnapshot());
        String next = g.next(nodeId, label).orElse(null);
        if (next == null) {
            complete(inst, new HashMap<>(inst.getContext()), null);
        } else {
            runFrom(inst, g, next);
        }
    }

    public ProcessInstance cancel(Long instanceId, String reason) {
        return tx.execute(s -> {
            ProcessInstance inst = instances.findById(instanceId)
                    .orElseThrow(() -> ApiException.notFound("Экземпляр процесса", instanceId));
            if (inst.isFinished()) {
                throw ApiException.conflict("INSTANCE_FINISHED", "Процесс уже завершён");
            }
            doCancel(inst, reason);
            return inst;
        });
    }

    private void cancelWaiting(String businessKey, String reason) {
        instances.findByBusinessKeyAndStatus(businessKey, ProcessInstance.Status.WAITING)
                .forEach(inst -> doCancel(inst, reason));
    }

    private void doCancel(ProcessInstance inst, String reason) {
        tasks.findByInstanceIdAndStatus(inst.getId(), ProcessTask.Status.OPEN)
                .forEach(t -> t.setStatus(ProcessTask.Status.CANCELLED));
        inst.setStatus(ProcessInstance.Status.CANCELLED);
        inst.setFinishedAt(Instant.now());
        inst.setWakeAt(null);
        write(inst, null, null, "WARN", "Процесс отменён: " + reason);
    }

    // =============================== симуляция ===============================

    public record SimulationStep(String nodeId, String type, String label, String message) {
    }

    /**
     * «Пробный прогон» процесса на тестовых данных без побочных эффектов: показывает путь по графу,
     * результаты условий и тексты уведомлений. Решение по согласованиям задаётся параметром.
     */
    public List<SimulationStep> simulate(ProcessGraph g, Map<String, Object> input, String approvalDecision) {
        Map<String, Object> ctx = new HashMap<>(input);
        List<SimulationStep> steps = new ArrayList<>();
        String current = g.trigger().map(Node::id).orElse(null);
        int count = 0;
        while (current != null && count++ < maxSteps) {
            final String nodeId = current;
            Node node = g.node(nodeId).orElse(null);
            if (node == null) {
                steps.add(new SimulationStep(nodeId, "ERROR", nodeId, "Узел не найден"));
                break;
            }
            String label = null;
            String msg;
            switch (node.type()) {
                case CONDITION -> {
                    boolean r = conditions.evaluate(node.config(), ctx);
                    label = r ? "true" : "false";
                    msg = "Условие: " + (r ? "ДА" : "НЕТ");
                }
                case ACTION -> msg = "Будет выполнено действие " + node.str("action")
                        + (node.str("status") != null ? " → " + node.str("status") : "");
                case NOTIFY -> msg = "Уведомление " + node.str("channel") + ": "
                        + templates.render(node.str("message"), ctx);
                case APPROVAL -> {
                    label = "rejected".equalsIgnoreCase(approvalDecision) ? "rejected" : "approved";
                    ctx.put("decision", label.toUpperCase());
                    ctx.put("decidedBy", "Тестовый пользователь");
                    ctx.put("decisionComment", "Тест");
                    msg = "Задача «" + templates.render(node.str("title", node.label()), ctx) + "» для роли "
                            + node.str("role") + " → " + label;
                }
                case TASK -> {
                    label = "done";
                    msg = "Задача для роли " + node.str("role");
                }
                case DELAY -> msg = "Ожидание " + node.str("minutes") + " мин.";
                case END -> msg = "Процесс завершён";
                default -> msg = "Старт";
            }
            steps.add(new SimulationStep(node.id(), node.type().name(), node.label(), msg));
            if (node.type() == ProcessGraph.NodeType.END) {
                break;
            }
            current = g.next(node.id(), label).orElse(null);
        }
        return steps;
    }

    // =============================== служебное ===============================

    private void waitHere(ProcessInstance inst, Map<String, Object> ctx, Instant wakeAt) {
        inst.setContext(ctx);
        inst.setStatus(ProcessInstance.Status.WAITING);
        inst.setWakeAt(wakeAt);
    }

    private void complete(ProcessInstance inst, Map<String, Object> ctx, Node node) {
        inst.setContext(ctx);
        inst.setStatus(ProcessInstance.Status.COMPLETED);
        inst.setFinishedAt(Instant.now());
        write(inst, node, "INFO", "Процесс завершён");
    }

    private void fail(ProcessInstance inst, Map<String, Object> ctx, Node node, String message) {
        inst.setContext(ctx);
        inst.setStatus(ProcessInstance.Status.FAILED);
        inst.setError(message.length() > 1000 ? message.substring(0, 1000) : message);
        inst.setFinishedAt(Instant.now());
        write(inst, node, "ERROR", message);
        log.warn("Процесс #{} завершился ошибкой: {}", inst.getId(), message);
    }

    private void write(ProcessInstance inst, Node node, String level, String message) {
        write(inst, node == null ? null : node.id(), node == null ? null : node.type().name(), level, message);
    }

    private void write(ProcessInstance inst, String nodeId, String nodeType, String level, String message) {
        logs.save(new ExecutionLog(inst.getId(), nodeId, nodeType, level, message));
    }

    public ProcessGraph parse(String json) {
        try {
            return mapper.readValue(json, ProcessGraph.class);
        } catch (JsonProcessingException e) {
            throw ApiException.badRequest("Некорректный формат модели процесса: " + e.getOriginalMessage());
        }
    }
}
