package kz.bizflow.workflow.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Модель бизнес-процесса, создаваемая в визуальном конструкторе: направленный граф узлов и переходов.
 * Хранится в БД в формате JSONB.
 *
 * @param nodes узлы процесса
 * @param edges переходы; поле when задаёт метку ветки («true»/«false» для условия,
 *              «approved»/«rejected» для согласования; пусто — безусловный переход)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProcessGraph(List<Node> nodes, List<Edge> edges) {

    public ProcessGraph {
        nodes = nodes == null ? new ArrayList<>() : nodes;
        edges = edges == null ? new ArrayList<>() : edges;
    }

    public enum NodeType { TRIGGER, CONDITION, ACTION, NOTIFY, APPROVAL, TASK, DELAY, END }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Node(String id, NodeType type, String label, double x, double y, Map<String, Object> config) {
        public Node {
            config = config == null ? Map.of() : config;
        }

        public String str(String key) {
            Object v = config.get(key);
            return v == null ? null : String.valueOf(v);
        }

        public String str(String key, String def) {
            String v = str(key);
            return v == null || v.isBlank() ? def : v;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Edge(String from, String to, String when) {
    }

    public Optional<Node> node(String id) {
        return nodes.stream().filter(n -> n.id().equals(id)).findFirst();
    }

    public Optional<Node> trigger() {
        return nodes.stream().filter(n -> n.type() == NodeType.TRIGGER).findFirst();
    }

    /**
     * Выбор следующего узла: сначала ищется переход с совпадающей меткой, затем — безусловный.
     */
    public Optional<String> next(String fromId, String label) {
        List<Edge> out = edges.stream().filter(e -> e.from().equals(fromId)).toList();
        if (label != null) {
            Optional<Edge> labeled = out.stream().filter(e -> label.equalsIgnoreCase(e.when())).findFirst();
            if (labeled.isPresent()) {
                return Optional.of(labeled.get().to());
            }
        }
        return out.stream().filter(e -> e.when() == null || e.when().isBlank()).map(Edge::to).findFirst();
    }
}
