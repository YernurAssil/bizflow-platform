package kz.bizflow.workflow.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import kz.bizflow.common.security.AuthUser;
import kz.bizflow.workflow.domain.ProcessDefinition;
import kz.bizflow.workflow.domain.ProcessInstance;
import kz.bizflow.workflow.domain.ProcessTask;
import kz.bizflow.workflow.model.ProcessGraph;
import kz.bizflow.workflow.model.ProcessGraph.Edge;
import kz.bizflow.workflow.model.ProcessGraph.Node;
import kz.bizflow.workflow.model.ProcessGraph.NodeType;
import kz.bizflow.workflow.repository.ExecutionLogRepository;
import kz.bizflow.workflow.repository.ProcessDefinitionRepository;
import kz.bizflow.workflow.repository.ProcessInstanceRepository;
import kz.bizflow.workflow.repository.ProcessTaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Проверка движка на типовом процессе «Согласование крупных заказов». */
class WorkflowEngineTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private ActionExecutor actions;
    private ProcessTaskRepository tasks;
    private WorkflowEngine engine;
    private ProcessDefinition definition;
    private final List<ProcessTask> savedTasks = new ArrayList<>();
    private final Map<Long, ProcessInstance> savedInstances = new HashMap<>();

    @BeforeEach
    void setUp() throws Exception {
        ProcessDefinitionRepository definitions = mock(ProcessDefinitionRepository.class);
        ProcessInstanceRepository instances = mock(ProcessInstanceRepository.class);
        tasks = mock(ProcessTaskRepository.class);
        ExecutionLogRepository logs = mock(ExecutionLogRepository.class);
        actions = mock(ActionExecutor.class);
        TransactionTemplate tx = new TransactionTemplate(mock(PlatformTransactionManager.class));
        engine = new WorkflowEngine(definitions, instances, tasks, logs, new ConditionEvaluator(), actions,
                new TemplateRenderer(), mapper, tx, 100);

        when(instances.save(any())).thenAnswer(inv -> {
            ProcessInstance i = inv.getArgument(0);
            if (i.getId() == null) {
                i.setId((long) savedInstances.size() + 1);
            }
            savedInstances.put(i.getId(), i);
            return i;
        });
        when(instances.findById(anyLong())).thenAnswer(inv -> Optional.ofNullable(savedInstances.get(inv.<Long>getArgument(0))));
        when(tasks.save(any())).thenAnswer(inv -> {
            ProcessTask t = inv.getArgument(0);
            t.setId((long) savedTasks.size() + 1);
            savedTasks.add(t);
            return t;
        });
        when(tasks.findById(anyLong())).thenAnswer(inv -> savedTasks.stream()
                .filter(t -> t.getId().equals(inv.getArgument(0))).findFirst());
        when(actions.execute(any(), anyMap())).thenReturn(new ActionExecutor.Outcome("ok", Map.of()));
        when(actions.notify(any(), anyMap(), any())).thenReturn(new ActionExecutor.Outcome("sent", Map.of()));

        definition = new ProcessDefinition();
        definition.setId(1L);
        definition.setName("Согласование крупных заказов");
        definition.setDefinition(mapper.writeValueAsString(orderApprovalGraph()));
    }

    static ProcessGraph orderApprovalGraph() {
        return new ProcessGraph(List.of(
                new Node("t1", NodeType.TRIGGER, "Старт", 0, 0, Map.of()),
                new Node("c1", NodeType.CONDITION, "Сумма > 1 млн", 0, 0, Map.of("conditions",
                        List.of(Map.of("field", "total", "operator", "GT", "value", "1000000")))),
                new Node("a1", NodeType.ACTION, "На согласование", 0, 0,
                        Map.of("action", "SET_ORDER_STATUS", "status", "PENDING_APPROVAL")),
                new Node("p1", NodeType.APPROVAL, "Согласование", 0, 0,
                        Map.of("role", "MANAGER", "title", "Согласовать {{orderNumber}}")),
                new Node("a2", NodeType.ACTION, "Подтвердить", 0, 0,
                        Map.of("action", "SET_ORDER_STATUS", "status", "CONFIRMED")),
                new Node("a3", NodeType.ACTION, "Отменить", 0, 0,
                        Map.of("action", "SET_ORDER_STATUS", "status", "CANCELLED")),
                new Node("n1", NodeType.NOTIFY, "Письмо", 0, 0,
                        Map.of("channel", "EMAIL", "to", "{{clientEmail}}", "message", "Заказ {{orderNumber}} подтверждён")),
                new Node("e1", NodeType.END, "Конец", 0, 0, Map.of())),
                List.of(new Edge("t1", "c1", null), new Edge("c1", "a1", "true"), new Edge("c1", "a2", "false"),
                        new Edge("a1", "p1", null), new Edge("p1", "a2", "approved"), new Edge("p1", "a3", "rejected"),
                        new Edge("a2", "n1", null), new Edge("n1", "e1", null), new Edge("a3", "e1", null)));
    }

    private static Map<String, Object> order(String total) {
        return new HashMap<>(Map.of("orderId", 7, "orderNumber", "ORD-2026-000007", "total", new BigDecimal(total),
                "clientEmail", "client@example.kz"));
    }

    @Test
    void smallOrderIsConfirmedAutomatically() {
        ProcessInstance inst = engine.start(definition, order("250000"), "evt-1");
        assertThat(inst.getStatus()).isEqualTo(ProcessInstance.Status.COMPLETED);
        verify(actions).execute(argThat(n -> n.id().equals("a2")), anyMap());
        verify(actions).notify(argThat(n -> n.id().equals("n1")), anyMap(), any());
        assertThat(savedTasks).isEmpty();
    }

    @Test
    void largeOrderWaitsForApprovalThenContinues() {
        ProcessInstance inst = engine.start(definition, order("1500000"), "evt-2");
        assertThat(inst.getStatus()).isEqualTo(ProcessInstance.Status.WAITING);
        assertThat(savedTasks).hasSize(1);
        assertThat(savedTasks.get(0).getTitle()).isEqualTo("Согласовать ORD-2026-000007");
        verify(actions).execute(argThat(n -> n.id().equals("a1")), anyMap());

        AuthUser manager = new AuthUser(2L, "manager", "Айгерим", List.of("MANAGER"), List.of());
        ProcessInstance after = engine.completeTask(1L, ProcessTask.Status.APPROVED, null, manager);

        assertThat(after.getStatus()).isEqualTo(ProcessInstance.Status.COMPLETED);
        assertThat(after.getContext()).containsEntry("decision", "APPROVED").containsEntry("decidedBy", "Айгерим");
        verify(actions).execute(argThat(n -> n.id().equals("a2")), anyMap());
    }

    @Test
    void rejectionRequiresCommentAndFollowsRejectedBranch() {
        engine.start(definition, order("2000000"), "evt-3");
        AuthUser manager = new AuthUser(2L, "manager", "Айгерим", List.of("MANAGER"), List.of());
        assertThatThrownBy(() -> engine.completeTask(1L, ProcessTask.Status.REJECTED, "", manager));

        engine.completeTask(1L, ProcessTask.Status.REJECTED, "Нет предоплаты", manager);
        verify(actions).execute(argThat(n -> n.id().equals("a3")), anyMap());
        verify(actions, never()).notify(any(), anyMap(), any());
    }

    @Test
    void userWithoutRoleCannotDecide() {
        engine.start(definition, order("2000000"), "evt-4");
        AuthUser employee = new AuthUser(3L, "employee", "Ерлан", List.of("EMPLOYEE"), List.of());
        assertThatThrownBy(() -> engine.completeTask(1L, ProcessTask.Status.APPROVED, null, employee))
                .hasMessageContaining("MANAGER");
    }

    @Test
    void failedActionMarksInstanceFailed() {
        when(actions.execute(argThat(n -> n != null && n.id().equals("a2")), anyMap()))
                .thenThrow(new IllegalStateException("Недостаточно товара на складе"));
        ProcessInstance inst = engine.start(definition, order("100"), "evt-5");
        assertThat(inst.getStatus()).isEqualTo(ProcessInstance.Status.FAILED);
        assertThat(inst.getError()).contains("Недостаточно товара");
        verify(actions, times(0)).notify(any(), anyMap(), any());
    }

    @Test
    void simulationHasNoSideEffects() {
        var steps = engine.simulate(orderApprovalGraph(), order("5000000"), "rejected");
        assertThat(steps).extracting(WorkflowEngine.SimulationStep::nodeId)
                .containsExactly("t1", "c1", "a1", "p1", "a3", "e1");
        verify(actions, never()).execute(any(), anyMap());
    }

    @Test
    void defaultGraphIsValid() {
        assertThat(new GraphValidator().validate(orderApprovalGraph()).errors()).isEmpty();
    }

    @Test
    void validatorFindsMissingBranches() {
        ProcessGraph broken = new ProcessGraph(List.of(
                new Node("t1", NodeType.TRIGGER, "Старт", 0, 0, Map.of()),
                new Node("t2", NodeType.TRIGGER, "Второй старт", 0, 0, Map.of()),
                new Node("c1", NodeType.CONDITION, "Условие", 0, 0, Map.of("conditions",
                        List.of(Map.of("field", "total", "operator", "WRONG", "value", "1")))),
                new Node("e1", NodeType.END, "Конец", 0, 0, Map.of())),
                List.of(new Edge("t1", "c1", null), new Edge("c1", "e1", "true"), new Edge("c1", "x9", null)));
        GraphValidator.Result r = new GraphValidator().validate(broken);
        assertThat(r.valid()).isFalse();
        assertThat(String.join("\n", r.errors()))
                .contains("ровно один узел")
                .contains("несуществующий узел")
                .contains("«Нет» (false)")
                .contains("неизвестный оператор");
    }
}
