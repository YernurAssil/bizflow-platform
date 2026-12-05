package kz.bizflow.report.jasper;

import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.design.JRDesignBand;
import net.sf.jasperreports.engine.design.JRDesignExpression;
import net.sf.jasperreports.engine.design.JRDesignField;
import net.sf.jasperreports.engine.design.JRDesignParameter;
import net.sf.jasperreports.engine.design.JRDesignSection;
import net.sf.jasperreports.engine.design.JRDesignStaticText;
import net.sf.jasperreports.engine.design.JRDesignStyle;
import net.sf.jasperreports.engine.design.JRDesignTextField;
import net.sf.jasperreports.engine.design.JRDesignVariable;
import net.sf.jasperreports.engine.design.JasperDesign;
import net.sf.jasperreports.engine.type.CalculationEnum;
import net.sf.jasperreports.engine.type.EvaluationTimeEnum;
import net.sf.jasperreports.engine.type.HorizontalTextAlignEnum;
import net.sf.jasperreports.engine.type.ModeEnum;
import net.sf.jasperreports.engine.type.OrientationEnum;
import net.sf.jasperreports.engine.type.StretchTypeEnum;
import net.sf.jasperreports.engine.type.TextAdjustEnum;
import net.sf.jasperreports.engine.type.VerticalTextAlignEnum;
import net.sf.jasperreports.engine.type.WhenNoDataTypeEnum;

import java.awt.Color;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Программное построение табличных аналитических отчётов через JasperDesign API.
 * Отчёт описывается списком колонок (поле, заголовок, ширина, тип, формат, итог) — это позволяет
 * добавлять новые отчёты без ручной вёрстки .jrxml, а пользователю — выбирать состав колонок.
 */
public final class TabularReportBuilder {

    public static final String P_COMPANY = "COMPANY";
    public static final String P_SUBTITLE = "SUBTITLE";
    public static final String P_GENERATED = "GENERATED";
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    public enum Type { TEXT, INTEGER, MONEY, QUANTITY, PERCENT }

    /** Описание колонки отчёта. weight — относительная ширина. */
    public record Column(String field, String header, int weight, Type type, boolean total) {
        public static Column text(String field, String header, int weight) {
            return new Column(field, header, weight, Type.TEXT, false);
        }

        public static Column money(String field, String header, int weight, boolean total) {
            return new Column(field, header, weight, Type.MONEY, total);
        }

        public static Column qty(String field, String header, int weight, boolean total) {
            return new Column(field, header, weight, Type.QUANTITY, total);
        }

        public static Column integer(String field, String header, int weight, boolean total) {
            return new Column(field, header, weight, Type.INTEGER, total);
        }

        public static Column percent(String field, String header, int weight) {
            return new Column(field, header, weight, Type.PERCENT, false);
        }

        Class<?> valueClass() {
            return switch (type) {
                case TEXT -> String.class;
                case INTEGER -> Long.class;
                default -> BigDecimal.class;
            };
        }

        String pattern() {
            return switch (type) {
                case MONEY -> "#,##0.00";
                case QUANTITY -> "#,##0.###";
                case INTEGER -> "#,##0";
                case PERCENT -> "#,##0.0'%'";
                case TEXT -> null;
            };
        }
    }

    private TabularReportBuilder() {
    }

    public static JasperReport build(String name, String title, List<Column> columns, boolean landscape) {
        try {
            JasperDesign d = new JasperDesign();
            d.setName(name);
            d.setPageWidth(landscape ? 842 : 595);
            d.setPageHeight(landscape ? 595 : 842);
            d.setOrientation(landscape ? OrientationEnum.LANDSCAPE : OrientationEnum.PORTRAIT);
            d.setLeftMargin(25);
            d.setRightMargin(25);
            d.setTopMargin(25);
            d.setBottomMargin(25);
            int width = d.getPageWidth() - 50;
            d.setColumnWidth(width);
            d.setWhenNoDataType(WhenNoDataTypeEnum.ALL_SECTIONS_NO_DETAIL);

            JRDesignStyle base = new JRDesignStyle();
            base.setName("Base");
            base.setDefault(true);
            base.setFontName("DejaVu Sans");
            base.setFontSize(8f);
            base.setPdfEncoding("Identity-H");
            base.setPdfEmbedded(Boolean.TRUE);
            d.addStyle(base);

            for (String p : List.of(P_COMPANY, P_SUBTITLE, P_GENERATED)) {
                JRDesignParameter param = new JRDesignParameter();
                param.setName(p);
                param.setValueClass(String.class);
                d.addParameter(param);
            }
            for (Column c : columns) {
                JRDesignField f = new JRDesignField();
                f.setName(c.field());
                f.setValueClass(c.valueClass());
                d.addField(f);
                if (c.total()) {
                    JRDesignVariable v = new JRDesignVariable();
                    v.setName("SUM_" + c.field());
                    v.setValueClass(c.valueClass());
                    v.setCalculation(CalculationEnum.SUM);
                    v.setExpression(new JRDesignExpression("$F{" + c.field() + "}"));
                    d.addVariable(v);
                }
            }

            int[] widths = widths(columns, width);

            // Заголовок отчёта
            JRDesignBand titleBand = new JRDesignBand();
            titleBand.setHeight(62);
            titleBand.addElement(text(0, 0, width, 14, "$P{" + P_COMPANY + "}", false, 9f, HorizontalTextAlignEnum.LEFT));
            JRDesignStaticText titleText = new JRDesignStaticText();
            titleText.setX(0);
            titleText.setY(16);
            titleText.setWidth(width);
            titleText.setHeight(22);
            titleText.setText(title);
            titleText.setFontSize(14f);
            titleText.setBold(Boolean.TRUE);
            titleBand.addElement(titleText);
            titleBand.addElement(text(0, 40, width, 14, "$P{" + P_SUBTITLE + "}", false, 9f, HorizontalTextAlignEnum.LEFT));
            d.setTitle(titleBand);

            // Шапка таблицы
            JRDesignBand header = new JRDesignBand();
            header.setHeight(24);
            int x = 0;
            for (int i = 0; i < columns.size(); i++) {
                JRDesignStaticText h = new JRDesignStaticText();
                h.setX(x);
                h.setY(0);
                h.setWidth(widths[i]);
                h.setHeight(24);
                h.setText(columns.get(i).header());
                h.setBold(Boolean.TRUE);
                h.setMode(ModeEnum.OPAQUE);
                h.setBackcolor(new Color(0xE8, 0xEE, 0xF5));
                h.setHorizontalTextAlign(HorizontalTextAlignEnum.CENTER);
                h.setVerticalTextAlign(VerticalTextAlignEnum.MIDDLE);
                border(h.getLineBox());
                header.addElement(h);
                x += widths[i];
            }
            d.setColumnHeader(header);

            // Строки данных
            JRDesignBand detail = new JRDesignBand();
            detail.setHeight(16);
            x = 0;
            for (int i = 0; i < columns.size(); i++) {
                Column c = columns.get(i);
                JRDesignTextField tf = text(x, 0, widths[i], 16, "$F{" + c.field() + "}", false, 8f,
                        c.type() == Type.TEXT ? HorizontalTextAlignEnum.LEFT : HorizontalTextAlignEnum.RIGHT);
                tf.setPattern(c.pattern());
                tf.setStretchType(StretchTypeEnum.CONTAINER_HEIGHT);
                border(tf.getLineBox());
                detail.addElement(tf);
                x += widths[i];
            }
            ((JRDesignSection) d.getDetailSection()).addBand(detail);

            // Итоги
            JRDesignBand summary = new JRDesignBand();
            summary.setHeight(20);
            x = 0;
            boolean labelPlaced = false;
            for (int i = 0; i < columns.size(); i++) {
                Column c = columns.get(i);
                if (c.total()) {
                    JRDesignTextField tf = text(x, 0, widths[i], 18, "$V{SUM_" + c.field() + "}", true, 8f,
                            HorizontalTextAlignEnum.RIGHT);
                    tf.setPattern(c.pattern());
                    border(tf.getLineBox());
                    summary.addElement(tf);
                } else if (!labelPlaced) {
                    JRDesignStaticText label = new JRDesignStaticText();
                    label.setX(x);
                    label.setY(0);
                    label.setWidth(widths[i]);
                    label.setHeight(18);
                    label.setText("Итого");
                    label.setBold(Boolean.TRUE);
                    label.setVerticalTextAlign(VerticalTextAlignEnum.MIDDLE);
                    summary.addElement(label);
                    labelPlaced = true;
                }
                x += widths[i];
            }
            d.setSummary(summary);

            // Нижний колонтитул
            JRDesignBand footer = new JRDesignBand();
            footer.setHeight(16);
            footer.addElement(text(0, 2, width / 2, 12, "\"Сформировано: \" + $P{" + P_GENERATED + "}", false, 7f,
                    HorizontalTextAlignEnum.LEFT));
            JRDesignTextField page = text(width / 2, 2, width - width / 2, 12,
                    "\"Страница \" + $V{PAGE_NUMBER}", false, 7f, HorizontalTextAlignEnum.RIGHT);
            page.setEvaluationTime(EvaluationTimeEnum.NOW);
            footer.addElement(page);
            d.setPageFooter(footer);

            return JasperCompileManager.compileReport(d);
        } catch (JRException e) {
            throw new IllegalStateException("Не удалось построить отчёт " + name + ": " + e.getMessage(), e);
        }
    }

    /**
     * Приведение значений строк к типам колонок (JDBC возвращает Long/Integer/Double/Timestamp,
     * а скомпилированный отчёт ожидает строго заданные классы полей).
     */
    public static List<Map<String, ?>> normalize(Collection<Map<String, Object>> rows, List<Column> columns) {
        List<Map<String, ?>> result = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            Map<String, Object> out = new HashMap<>();
            for (Column c : columns) {
                Object v = row.get(c.field());
                out.put(c.field(), convert(v, c.type()));
            }
            result.add(out);
        }
        return result;
    }

    static Object convert(Object v, Type type) {
        if (v == null) {
            return null;
        }
        return switch (type) {
            case TEXT -> {
                if (v instanceof Timestamp ts) {
                    yield ts.toLocalDateTime().format(DATE_TIME);
                }
                if (v instanceof OffsetDateTime odt) {
                    yield odt.format(DATE_TIME);
                }
                if (v instanceof java.sql.Date sd) {
                    yield sd.toLocalDate().format(DATE);
                }
                if (v instanceof LocalDate ld) {
                    yield ld.format(DATE);
                }
                yield String.valueOf(v);
            }
            case INTEGER -> ((Number) v).longValue();
            default -> v instanceof BigDecimal bd ? bd : new BigDecimal(v.toString());
        };
    }

    private static int[] widths(List<Column> columns, int total) {
        int sum = columns.stream().mapToInt(Column::weight).sum();
        int[] w = new int[columns.size()];
        int used = 0;
        for (int i = 0; i < w.length; i++) {
            w[i] = i == w.length - 1 ? total - used : total * columns.get(i).weight() / sum;
            used += w[i];
        }
        return w;
    }

    private static JRDesignTextField text(int x, int y, int w, int h, String expression, boolean bold, float size,
                                          HorizontalTextAlignEnum align) {
        JRDesignTextField tf = new JRDesignTextField();
        tf.setX(x);
        tf.setY(y);
        tf.setWidth(w);
        tf.setHeight(h);
        tf.setExpression(new JRDesignExpression(expression));
        tf.setBold(bold);
        tf.setFontSize(size);
        tf.setHorizontalTextAlign(align);
        tf.setVerticalTextAlign(VerticalTextAlignEnum.MIDDLE);
        tf.setBlankWhenNull(true);
        tf.setTextAdjust(TextAdjustEnum.STRETCH_HEIGHT);
        return tf;
    }

    private static void border(net.sf.jasperreports.engine.JRLineBox box) {
        box.getPen().setLineWidth(0.5f);
        box.setLeftPadding(3);
        box.setRightPadding(3);
    }
}
