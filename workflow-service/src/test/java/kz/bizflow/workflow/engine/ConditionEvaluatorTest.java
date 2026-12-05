package kz.bizflow.workflow.engine;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ConditionEvaluatorTest {

    private final ConditionEvaluator evaluator = new ConditionEvaluator();

    private static Map<String, Object> cond(String field, String op, String value) {
        return Map.of("field", field, "operator", op, "value", value);
    }

    @Test
    void numericComparisonWorksForBigDecimalAndStrings() {
        Map<String, Object> ctx = Map.of("total", new BigDecimal("1500000.00"));
        assertThat(evaluator.evaluate(Map.of("conditions", List.of(cond("total", "GT", "1000000"))), ctx)).isTrue();
        assertThat(evaluator.evaluate(Map.of("conditions", List.of(cond("total", "LTE", "1 000 000"))), ctx)).isFalse();
    }

    @Test
    void stringEqualityIgnoresCase() {
        assertThat(evaluator.single("segment", "EQ", "vip", Map.of("segment", "VIP"))).isTrue();
        assertThat(evaluator.single("segment", "NEQ", "RETAIL", Map.of("segment", "VIP"))).isTrue();
    }

    @Test
    void inAndContainsAndEmptiness() {
        Map<String, Object> ctx = Map.of("channel", "MARKETPLACE", "comment", "Срочная доставка", "email", "");
        assertThat(evaluator.single("channel", "IN", "WEBSITE, MARKETPLACE", ctx)).isTrue();
        assertThat(evaluator.single("comment", "CONTAINS", "срочн", ctx)).isTrue();
        assertThat(evaluator.single("email", "IS_EMPTY", null, ctx)).isTrue();
        assertThat(evaluator.single("missing", "IS_NOT_EMPTY", null, ctx)).isFalse();
    }

    @Test
    void booleanValues() {
        assertThat(evaluator.single("fullyPaid", "EQ", "true", Map.of("fullyPaid", true))).isTrue();
        assertThat(evaluator.single("fullyPaid", "EQ", "true", Map.of("fullyPaid", false))).isFalse();
    }

    @Test
    void andOrLogic() {
        Map<String, Object> ctx = Map.of("total", 200, "segment", "VIP");
        List<Object> conditions = List.of(cond("total", "GT", "1000"), cond("segment", "EQ", "VIP"));
        assertThat(evaluator.evaluate(Map.of("logic", "AND", "conditions", conditions), ctx)).isFalse();
        assertThat(evaluator.evaluate(Map.of("logic", "OR", "conditions", conditions), ctx)).isTrue();
    }

    @Test
    void nestedPathResolution() {
        Map<String, Object> ctx = Map.of("client", Map.of("segment", "WHOLESALE"));
        assertThat(evaluator.single("client.segment", "EQ", "WHOLESALE", ctx)).isTrue();
    }

    @Test
    void templateRendering() {
        TemplateRenderer r = new TemplateRenderer();
        String text = r.render("Заказ {{orderNumber}} на {{ total }} ₸ {{unknown}}",
                Map.of("orderNumber", "ORD-2026-000001", "total", new BigDecimal("1250000.00")));
        assertThat(text).isEqualTo("Заказ ORD-2026-000001 на 1 250 000 ₸ ");
    }
}
