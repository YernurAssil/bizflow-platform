package kz.bizflow.report.jasper;

import kz.bizflow.report.jasper.JasperRenderer.Format;
import kz.bizflow.report.jasper.TabularReportBuilder.Column;
import net.sf.jasperreports.engine.JasperReport;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет, что шаблоны печатных форм компилируются и формируют корректный PDF с кириллицей,
 * а программно построенные отчёты экспортируются в PDF и XLSX.
 */
class TemplatesCompileTest {

    private final JasperRenderer renderer = new JasperRenderer();

    private static Map<String, ?> item(int n, String name, String qty, String price) {
        Map<String, Object> m = new HashMap<>();
        m.put("rowNum", n);
        m.put("sku", "SKU-" + n);
        m.put("name", name);
        m.put("unit", "шт");
        m.put("quantity", new BigDecimal(qty));
        m.put("price", new BigDecimal(price));
        m.put("lineTotal", new BigDecimal(qty).multiply(new BigDecimal(price)));
        m.put("vatAmount", new BigDecimal("100.00"));
        return m;
    }

    private static Map<String, Object> params() {
        Map<String, Object> p = new HashMap<>();
        p.put("COMPANY_NAME", "ТОО «Тест»");
        p.put("COMPANY_BIN", "210140012345");
        p.put("COMPANY_ADDRESS", "г. Алматы");
        p.put("COMPANY_BANK", "АО «Банк»");
        p.put("COMPANY_IIK", "KZ000000000000000000");
        p.put("COMPANY_BIK", "HSBKKZKX");
        p.put("COMPANY_KBE", "17");
        p.put("DIRECTOR", "Иванов И. И.");
        p.put("ACCOUNTANT", "Петрова А. А.");
        p.put("DOC_NUMBER", "INV-2026-000001");
        p.put("DOC_DATE", "04.12.2026");
        p.put("DUE_DATE", "14.12.2026");
        p.put("CLIENT_NAME", "ТОО «Покупатель»");
        p.put("ORDER_NUMBER", "ORD-2026-000001");
        p.put("WAREHOUSE", "Основной склад");
        p.put("TOTAL", new BigDecimal("11600.00"));
        p.put("VAT_TOTAL", new BigDecimal("1600.00"));
        p.put("VAT_RATE", new BigDecimal("16"));
        p.put("TOTAL_IN_WORDS", "Одиннадцать тысяч шестьсот тенге 00 тиын");
        return p;
    }

    @Test
    void invoiceTemplateRendersPdf() {
        JasperReport report = renderer.compile(renderer.classpathTemplate("reports/invoice.jrxml"));
        byte[] pdf = renderer.export(renderer.fill(report, params(),
                List.of(item(1, "Рис длиннозёрный 5 кг", "2", "3450"), item(2, "Сахар 1 кг", "5", "560"))), Format.PDF);
        assertThat(new String(pdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
    }

    @Test
    void waybillTemplateRendersPdf() {
        JasperReport report = renderer.compile(renderer.classpathTemplate("reports/waybill.jrxml"));
        byte[] pdf = renderer.export(renderer.fill(report, params(), List.of(item(1, "Бумага А4", "10", "2750"))),
                Format.PDF);
        assertThat(pdf.length).isGreaterThan(1000);
    }

    @Test
    void tabularReportExportsPdfAndXlsx() {
        List<Column> cols = List.of(Column.text("name", "Наименование", 30), Column.qty("qty", "Кол-во", 10, true),
                Column.money("sum", "Сумма", 12, true), Column.percent("pct", "Маржа", 8));
        JasperReport report = TabularReportBuilder.build("test", "Тестовый отчёт", cols, true);
        List<Map<String, Object>> rows = List.of(
                new HashMap<>(Map.of("name", "Товар А", "qty", 3L, "sum", 1500.5, "pct", new BigDecimal("31.2"))),
                new HashMap<>(Map.of("name", "Товар Б", "qty", 2, "sum", new BigDecimal("700"), "pct", 12)));
        Map<String, Object> p = Map.of(TabularReportBuilder.P_COMPANY, "ТОО «Тест»",
                TabularReportBuilder.P_SUBTITLE, "Период: 2026-12-01 — 2026-12-04",
                TabularReportBuilder.P_GENERATED, "04.12.2026 12:00");
        var print = renderer.fill(report, p, TabularReportBuilder.normalize(rows, cols));
        assertThat(new String(renderer.export(print, Format.PDF), 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
        byte[] xlsx = renderer.export(print, Format.XLSX);
        assertThat(xlsx[0]).isEqualTo((byte) 'P'); // XLSX — ZIP-архив (сигнатура PK)
        assertThat(xlsx[1]).isEqualTo((byte) 'K');
    }
}
