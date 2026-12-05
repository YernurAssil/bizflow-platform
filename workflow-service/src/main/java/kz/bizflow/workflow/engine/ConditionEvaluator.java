package kz.bizflow.workflow.engine;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Вычисление условий узла CONDITION. Условие задаётся в конструкторе без кода:
 * <pre>{"logic": "AND", "conditions": [{"field": "total", "operator": "GT", "value": "1000000"}]}</pre>
 * Поле может быть вложенным (через точку: {@code client.segment}). Числа сравниваются как BigDecimal,
 * строки — без учёта регистра.
 */
@Component
public class ConditionEvaluator {

    public enum Operator { EQ, NEQ, GT, GTE, LT, LTE, CONTAINS, IN, IS_EMPTY, IS_NOT_EMPTY }

    public boolean evaluate(Map<String, Object> config, Map<String, Object> context) {
        Object raw = config.get("conditions");
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            return true; // пустое условие считается истинным
        }
        boolean or = "OR".equalsIgnoreCase(String.valueOf(config.getOrDefault("logic", "AND")));
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> c)) {
                continue;
            }
            boolean result = single(String.valueOf(c.get("field")), String.valueOf(c.get("operator")),
                    c.get("value") == null ? null : String.valueOf(c.get("value")), context);
            if (or && result) {
                return true;
            }
            if (!or && !result) {
                return false;
            }
        }
        return !or;
    }

    boolean single(String field, String operator, String expected, Map<String, Object> context) {
        Object actual = resolve(field, context);
        Operator op;
        try {
            op = Operator.valueOf(operator.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Неизвестный оператор условия: " + operator);
        }
        return switch (op) {
            case IS_EMPTY -> isEmpty(actual);
            case IS_NOT_EMPTY -> !isEmpty(actual);
            case EQ -> compare(actual, expected) == 0;
            case NEQ -> compare(actual, expected) != 0;
            case GT -> compare(actual, expected) > 0;
            case GTE -> compare(actual, expected) >= 0;
            case LT -> compare(actual, expected) < 0;
            case LTE -> compare(actual, expected) <= 0;
            case CONTAINS -> actual != null && expected != null
                    && String.valueOf(actual).toLowerCase().contains(expected.toLowerCase());
            case IN -> actual != null && expected != null && Arrays.stream(expected.split(","))
                    .map(String::trim).anyMatch(v -> v.equalsIgnoreCase(String.valueOf(actual)));
        };
    }

    /** Значение переменной контекста по пути «a.b.c». */
    @SuppressWarnings("unchecked")
    public static Object resolve(String path, Map<String, Object> context) {
        if (path == null || path.isBlank()) {
            return null;
        }
        Object current = context;
        for (String part : path.split("\\.")) {
            if (current instanceof Map<?, ?> map) {
                current = ((Map<String, Object>) map).get(part);
            } else {
                return null;
            }
        }
        return current;
    }

    private static boolean isEmpty(Object v) {
        if (v == null) {
            return true;
        }
        if (v instanceof Collection<?> c) {
            return c.isEmpty();
        }
        return String.valueOf(v).isBlank();
    }

    /**
     * Сравнение: если обе стороны — числа, сравниваются численно; если ожидается булево — как булево;
     * иначе — как строки без учёта регистра. null меньше любого значения.
     */
    static int compare(Object actual, String expected) {
        if (actual == null && (expected == null || expected.isEmpty())) {
            return 0;
        }
        if (actual == null) {
            return -1;
        }
        if (expected == null) {
            return 1;
        }
        BigDecimal a = toNumber(actual);
        BigDecimal b = toNumber(expected);
        if (a != null && b != null) {
            return a.compareTo(b);
        }
        if (actual instanceof Boolean bool) {
            return bool == Boolean.parseBoolean(expected) ? 0 : 1;
        }
        return String.valueOf(actual).compareToIgnoreCase(expected);
    }

    private static BigDecimal toNumber(Object v) {
        if (v instanceof Number n) {
            return new BigDecimal(n.toString());
        }
        try {
            return new BigDecimal(String.valueOf(v).trim().replace(" ", "").replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
