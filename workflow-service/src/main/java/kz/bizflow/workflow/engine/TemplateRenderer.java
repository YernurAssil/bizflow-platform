package kz.bizflow.workflow.engine;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Подстановка переменных контекста в тексты уведомлений и комментариев: «Заказ {{orderNumber}} на {{total}} ₸».
 * Числа форматируются с разделителем разрядов (1 250 000), отсутствующие переменные заменяются пустой строкой.
 */
@Component
public class TemplateRenderer {

    private static final Pattern VAR = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_.]+)\\s*}}");

    public String render(String template, Map<String, Object> context) {
        if (template == null) {
            return null;
        }
        Matcher m = VAR.matcher(template);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            Object value = ConditionEvaluator.resolve(m.group(1), context);
            m.appendReplacement(sb, Matcher.quoteReplacement(format(value)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    static String format(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Number n) {
            BigDecimal bd = new BigDecimal(n.toString());
            DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.forLanguageTag("ru"));
            symbols.setGroupingSeparator(' ');
            symbols.setDecimalSeparator(',');
            DecimalFormat df = new DecimalFormat(bd.scale() > 0 && bd.stripTrailingZeros().scale() > 0
                    ? "#,##0.00" : "#,##0", symbols);
            return df.format(bd);
        }
        return String.valueOf(value);
    }
}
