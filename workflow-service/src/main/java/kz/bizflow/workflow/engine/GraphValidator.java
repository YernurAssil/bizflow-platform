package kz.bizflow.workflow.engine;

import kz.bizflow.workflow.model.ProcessGraph;
import kz.bizflow.workflow.model.ProcessGraph.Edge;
import kz.bizflow.workflow.model.ProcessGraph.Node;
import kz.bizflow.workflow.model.ProcessGraph.NodeType;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Статическая проверка корректности модели процесса перед сохранением и активацией.
 * Ошибки (errors) блокируют активацию; предупреждения (warnings) — нет.
 */
@Component
public class GraphValidator {

    public record Result(List<String> errors, List<String> warnings) {
        public boolean valid() {
            return errors.isEmpty();
        }
    }

    private static final Set<String> ACTIONS = Set.of("SET_ORDER_STATUS", "CREATE_PURCHASE_REQUEST",
            "DECIDE_PURCHASE_REQUEST", "SET_VARIABLE");
    private static final Set<String> CHANNELS = Set.of("EMAIL", "TELEGRAM", "WEBHOOK", "SMS");

    public Result validate(ProcessGraph g) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        Map<String, Node> nodes = g.nodes().stream().collect(Collectors.toMap(Node::id, n -> n, (a, b) -> {
            errors.add("Повторяющийся идентификатор узла: " + a.id());
            return a;
        }));

        long triggers = g.nodes().stream().filter(n -> n.type() == NodeType.TRIGGER).count();
        if (triggers != 1) {
            errors.add("Процесс должен содержать ровно один узел «Старт» (найдено: " + triggers + ")");
        }
        if (g.nodes().stream().noneMatch(n -> n.type() == NodeType.END)) {
            warnings.add("Нет узла «Конец»: процесс завершится в последнем узле без исходящих переходов");
        }
        for (Edge e : g.edges()) {
            if (!nodes.containsKey(e.from()) || !nodes.containsKey(e.to())) {
                errors.add("Переход " + e.from() + " → " + e.to() + " ссылается на несуществующий узел");
            }
        }
        for (Node n : g.nodes()) {
            List<Edge> out = g.edges().stream().filter(e -> e.from().equals(n.id())).toList();
            Set<String> labels = out.stream().map(e -> e.when() == null ? "" : e.when().toLowerCase())
                    .collect(Collectors.toSet());
            String name = "«" + (n.label() == null ? n.id() : n.label()) + "»";
            if (n.type() == null) {
                errors.add("У узла " + n.id() + " не задан тип");
                continue;
            }
            switch (n.type()) {
                case TRIGGER -> {
                    if (g.edges().stream().anyMatch(e -> e.to().equals(n.id()))) {
                        errors.add("В узел «Старт» не может вести переход");
                    }
                }
                case END -> {
                    if (!out.isEmpty()) {
                        errors.add("Из узла «Конец» не может быть переходов");
                    }
                }
                case CONDITION -> {
                    if (!labels.contains("true") || !labels.contains("false")) {
                        errors.add("Условие " + name + " должно иметь ветки «Да» (true) и «Нет» (false)");
                    }
                    Object conds = n.config().get("conditions");
                    if (!(conds instanceof List<?> list) || list.isEmpty()) {
                        warnings.add("Условие " + name + " пустое и всегда истинно");
                    } else {
                        for (Object c : list) {
                            if (c instanceof Map<?, ?> m) {
                                try {
                                    ConditionEvaluator.Operator.valueOf(String.valueOf(m.get("operator")).toUpperCase());
                                } catch (IllegalArgumentException ex) {
                                    errors.add("Условие " + name + ": неизвестный оператор " + m.get("operator"));
                                }
                                if (m.get("field") == null || String.valueOf(m.get("field")).isBlank()) {
                                    errors.add("Условие " + name + ": не указано поле");
                                }
                            }
                        }
                    }
                }
                case APPROVAL -> {
                    if (!labels.contains("approved") || !labels.contains("rejected")) {
                        errors.add("Согласование " + name + " должно иметь ветки «Согласовано» и «Отклонено»");
                    }
                    if (n.str("role") == null) {
                        errors.add("Согласование " + name + ": не указана роль согласующего");
                    }
                }
                case ACTION -> {
                    String action = n.str("action");
                    if (action == null || !ACTIONS.contains(action)) {
                        errors.add("Действие " + name + ": неизвестный тип действия " + action);
                    }
                    if ("SET_ORDER_STATUS".equals(action) && n.str("status") == null) {
                        errors.add("Действие " + name + ": не указан целевой статус заказа");
                    }
                }
                case NOTIFY -> {
                    if (n.str("channel") == null || !CHANNELS.contains(n.str("channel"))) {
                        errors.add("Уведомление " + name + ": неизвестный канал " + n.str("channel"));
                    }
                    if (n.str("message") == null) {
                        errors.add("Уведомление " + name + ": не задан текст сообщения");
                    }
                }
                case DELAY -> {
                    try {
                        if (Integer.parseInt(n.str("minutes", "0")) <= 0) {
                            errors.add("Задержка " + name + ": укажите положительное число минут");
                        }
                    } catch (NumberFormatException ex) {
                        errors.add("Задержка " + name + ": некорректное число минут");
                    }
                }
                case TASK -> {
                    if (n.str("role") == null) {
                        errors.add("Задача " + name + ": не указана роль исполнителя");
                    }
                }
            }
            if (n.type() != NodeType.END && n.type() != NodeType.CONDITION && n.type() != NodeType.APPROVAL
                    && out.isEmpty()) {
                warnings.add("Из узла " + name + " нет перехода — процесс завершится на нём");
            }
        }
        // достижимость узлов от старта
        g.trigger().ifPresent(start -> {
            Set<String> visited = new HashSet<>();
            Deque<String> queue = new ArrayDeque<>(List.of(start.id()));
            while (!queue.isEmpty()) {
                String id = queue.poll();
                if (visited.add(id)) {
                    g.edges().stream().filter(e -> e.from().equals(id)).map(Edge::to).forEach(queue::add);
                }
            }
            g.nodes().stream().filter(n -> !visited.contains(n.id()))
                    .forEach(n -> warnings.add("Узел «" + n.label() + "» недостижим от старта"));
            if (hasCycle(g)) {
                warnings.add("Граф содержит цикл: убедитесь, что из него есть выход (ограничение — 100 шагов)");
            }
        });
        return new Result(errors, warnings);
    }

    private static boolean hasCycle(ProcessGraph g) {
        Set<String> done = new HashSet<>();
        Set<String> stack = new HashSet<>();
        for (Node n : g.nodes()) {
            if (dfs(n.id(), g, done, stack)) {
                return true;
            }
        }
        return false;
    }

    private static boolean dfs(String id, ProcessGraph g, Set<String> done, Set<String> stack) {
        if (stack.contains(id)) {
            return true;
        }
        if (!done.add(id)) {
            return false;
        }
        stack.add(id);
        for (Edge e : g.edges()) {
            if (e.from().equals(id) && dfs(e.to(), g, done, stack)) {
                return true;
            }
        }
        stack.remove(id);
        return false;
    }
}
