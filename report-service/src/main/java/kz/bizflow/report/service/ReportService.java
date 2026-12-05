package kz.bizflow.report.service;

import kz.bizflow.common.security.CurrentUser;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.report.config.CompanyProperties;
import kz.bizflow.report.jasper.JasperRenderer;
import kz.bizflow.report.jasper.JasperRenderer.Format;
import kz.bizflow.report.jasper.TabularReportBuilder;
import kz.bizflow.report.jasper.TabularReportBuilder.Column;
import kz.bizflow.report.util.AmountInWords;
import net.sf.jasperreports.engine.JasperReport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Формирование отчётов: печатные формы по шаблонам .jrxml (с возможностью замены пользовательскими)
 * и табличные аналитические отчёты, собираемые программно.
 */
@Service
public class ReportService {

    /** Готовый файл отчёта. */
    public record Rendered(byte[] content, String fileName, Format format) {
    }

    /** Описание отчёта в каталоге для интерфейса. */
    public record ReportInfo(String code, String name, String description, List<String> params, List<String> formats) {
    }

    public static final List<ReportInfo> CATALOG = List.of(
            new ReportInfo("invoice", "Счёт на оплату", "Печатная форма счёта по выставленному счёту",
                    List.of("invoiceId"), List.of("pdf")),
            new ReportInfo("waybill", "Накладная на отпуск запасов (З-2)", "Печатная форма накладной по заказу",
                    List.of("orderId"), List.of("pdf")),
            new ReportInfo("stock-balance", "Остатки товаров на складах", "Количество, резерв, стоимость запасов",
                    List.of("warehouseId"), List.of("pdf", "xlsx")),
            new ReportInfo("stock-turnover", "Оборотная ведомость по складу", "Остаток на начало, приход, расход, остаток на конец",
                    List.of("from", "to", "warehouseId"), List.of("pdf", "xlsx")),
            new ReportInfo("sales-by-product", "Продажи по товарам", "Выручка, себестоимость, валовая прибыль и маржа",
                    List.of("from", "to"), List.of("pdf", "xlsx")),
            new ReportInfo("orders-register", "Реестр заказов", "Все заказы за период со статусами оплаты",
                    List.of("from", "to"), List.of("pdf", "xlsx")),
            new ReportInfo("receivables", "Дебиторская задолженность", "Неоплаченные счета и просрочка в днях",
                    List.of(), List.of("pdf", "xlsx")),
            new ReportInfo("pnl", "Отчёт о прибылях и убытках (упрощённый)", "Управленческий P&L за период",
                    List.of("from", "to"), List.of("pdf", "xlsx")));

    private static final DateTimeFormatter D = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final ReportDataService data;
    private final JasperRenderer renderer;
    private final CompanyProperties company;
    private final JdbcTemplate jdbc;
    private final ZoneId zone;
    private final Map<String, JasperReport> tabularCache = new ConcurrentHashMap<>();

    public ReportService(ReportDataService data, JasperRenderer renderer, CompanyProperties company, JdbcTemplate jdbc,
                         @Value("${bizflow.timezone:Asia/Almaty}") String zone) {
        this.data = data;
        this.renderer = renderer;
        this.company = company;
        this.jdbc = jdbc;
        this.zone = ZoneId.of(zone);
    }

    // ------------------------------ печатные формы ------------------------------

    public Rendered invoice(Long invoiceId) {
        Map<String, Object> inv = data.invoice(invoiceId);
        Long orderId = ((Number) inv.get("order_id")).longValue();
        BigDecimal total = (BigDecimal) inv.get("amount");
        Map<String, Object> p = companyParams();
        p.put("DOC_NUMBER", inv.get("number"));
        p.put("DOC_DATE", date(inv.get("issue_date")));
        p.put("DUE_DATE", date(inv.get("due_date")));
        p.put("CLIENT_NAME", inv.get("client_name"));
        p.put("ORDER_NUMBER", inv.get("order_number"));
        p.put("TOTAL", total);
        p.put("VAT_TOTAL", inv.get("vat_amount"));
        p.put("VAT_RATE", inv.get("vat_rate"));
        p.put("TOTAL_IN_WORDS", AmountInWords.tenge(total));
        JasperReport report = renderer.cached("INVOICE", template("INVOICE", "reports/invoice.jrxml"));
        byte[] pdf = renderer.export(renderer.fill(report, p, items(orderId)), Format.PDF);
        return new Rendered(pdf, "Счет_" + inv.get("number") + ".pdf", Format.PDF);
    }

    public Rendered waybill(Long orderId) {
        Map<String, Object> order = data.order(orderId);
        String status = String.valueOf(order.get("status"));
        if (!List.of("CONFIRMED", "SHIPPED", "COMPLETED").contains(status)) {
            throw ApiException.business("ORDER_NOT_CONFIRMED", "Накладная формируется по подтверждённому заказу");
        }
        BigDecimal total = (BigDecimal) order.get("total");
        Map<String, Object> p = companyParams();
        p.put("DOC_NUMBER", "Н-" + order.get("number"));
        p.put("DOC_DATE", order.get("shipped_at") != null ? date(order.get("shipped_at")) : LocalDate.now(zone).format(D));
        p.put("CLIENT_NAME", order.get("client_name"));
        p.put("ORDER_NUMBER", order.get("number"));
        p.put("WAREHOUSE", order.get("warehouse") == null ? "—" : order.get("warehouse"));
        p.put("TOTAL", total);
        p.put("VAT_TOTAL", order.get("vat_total"));
        p.put("TOTAL_IN_WORDS", AmountInWords.tenge(total));
        JasperReport report = renderer.cached("WAYBILL", template("WAYBILL", "reports/waybill.jrxml"));
        byte[] pdf = renderer.export(renderer.fill(report, p, items(orderId)), Format.PDF);
        return new Rendered(pdf, "Накладная_" + order.get("number") + ".pdf", Format.PDF);
    }

    private List<Map<String, ?>> items(Long orderId) {
        List<Map<String, ?>> rows = new ArrayList<>();
        for (Map<String, Object> r : data.orderItems(orderId)) {
            Map<String, Object> m = new HashMap<>();
            m.put("rowNum", ((Number) r.get("row_num")).intValue());
            m.put("sku", r.get("sku"));
            m.put("name", r.get("name"));
            m.put("unit", r.get("unit"));
            m.put("quantity", r.get("quantity"));
            m.put("price", r.get("price"));
            m.put("lineTotal", r.get("line_total"));
            m.put("vatAmount", r.get("vat_amount"));
            rows.add(m);
        }
        return rows;
    }

    /** Пользовательский шаблон (если загружен) или шаблон по умолчанию. */
    public String template(String code, String defaultPath) {
        List<String> custom = jdbc.queryForList("select jrxml from reporting.report_templates where code = ?",
                String.class, code);
        return custom.isEmpty() ? renderer.classpathTemplate(defaultPath) : custom.get(0);
    }

    public String defaultTemplate(String code) {
        return renderer.classpathTemplate(defaultPath(code));
    }

    /** Загрузка шаблона: перед сохранением шаблон компилируется — ошибочный шаблон не попадёт в систему. */
    public void saveTemplate(String code, String jrxml) {
        String path = defaultPath(code);
        renderer.compile(jrxml);
        jdbc.update("""
                insert into reporting.report_templates (code, name, jrxml, uploaded_by, uploaded_at)
                values (?, ?, ?, ?, now())
                on conflict (code) do update set jrxml = excluded.jrxml, uploaded_by = excluded.uploaded_by,
                    uploaded_at = now()""", code, path, jrxml, CurrentUser.username());
    }

    public void resetTemplate(String code) {
        defaultPath(code);
        jdbc.update("delete from reporting.report_templates where code = ?", code);
    }

    public List<Map<String, Object>> templates() {
        List<Map<String, Object>> custom = jdbc.queryForList(
                "select code, uploaded_by, uploaded_at from reporting.report_templates");
        List<Map<String, Object>> result = new ArrayList<>();
        for (String code : List.of("INVOICE", "WAYBILL")) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", code);
            m.put("name", code.equals("INVOICE") ? "Счёт на оплату" : "Накладная З-2");
            custom.stream().filter(c -> code.equals(c.get("code"))).findFirst().ifPresentOrElse(c -> {
                m.put("custom", true);
                m.put("uploadedBy", c.get("uploaded_by"));
                m.put("uploadedAt", c.get("uploaded_at"));
            }, () -> m.put("custom", false));
            result.add(m);
        }
        return result;
    }

    private static String defaultPath(String code) {
        return switch (code) {
            case "INVOICE" -> "reports/invoice.jrxml";
            case "WAYBILL" -> "reports/waybill.jrxml";
            default -> throw ApiException.badRequest("Неизвестный шаблон: " + code);
        };
    }

    // ------------------------------ аналитические отчёты ------------------------------

    public Rendered stockBalance(Long warehouseId, Format format) {
        List<Column> cols = List.of(Column.text("sku", "Артикул", 9), Column.text("name", "Наименование", 26),
                Column.text("warehouse", "Склад", 14), Column.text("unit", "Ед.", 5),
                Column.qty("quantity", "Остаток", 9, true), Column.qty("reserved", "Резерв", 8, true),
                Column.qty("available", "Доступно", 9, true), Column.money("cost", "Себест. ед.", 10, false),
                Column.money("stock_value", "Стоимость", 12, true));
        return tabular("stock-balance", "Остатки товаров на складах", cols, true,
                "на " + LocalDate.now(zone).format(D), data.stockBalance(warehouseId), format);
    }

    public Rendered stockTurnover(Period p, Long warehouseId, Format format) {
        List<Column> cols = List.of(Column.text("sku", "Артикул", 10), Column.text("name", "Наименование", 30),
                Column.text("unit", "Ед.", 6), Column.qty("opening", "Остаток на начало", 11, true),
                Column.qty("receipts", "Приход", 10, true), Column.qty("issues", "Расход", 10, true),
                Column.qty("closing", "Остаток на конец", 11, true),
                Column.money("closing_value", "Стоимость на конец", 12, true));
        return tabular("stock-turnover", "Оборотная ведомость по складу", cols, true,
                "Период: " + p.label(), data.stockTurnover(p, warehouseId), format);
    }

    public Rendered salesByProduct(Period p, Format format) {
        List<Column> cols = List.of(Column.text("sku", "Артикул", 9), Column.text("name", "Наименование", 24),
                Column.integer("orders", "Заказов", 7, true), Column.qty("quantity", "Кол-во", 8, true),
                Column.money("revenue", "Выручка с НДС", 12, true), Column.money("vat", "НДС", 10, true),
                Column.money("cost", "Себестоимость", 12, true), Column.money("gross_profit", "Валовая прибыль", 12, true),
                Column.percent("margin_pct", "Маржа", 7));
        return tabular("sales-by-product", "Продажи по товарам", cols, true, "Период: " + p.label(),
                data.salesByProduct(p), format);
    }

    public Rendered ordersRegister(Period p, Format format) {
        List<Column> cols = List.of(Column.text("number", "Номер", 14), Column.text("created_at", "Дата", 12),
                Column.text("client_name", "Клиент", 26), Column.text("channel", "Канал", 10),
                Column.text("status", "Статус", 12), Column.text("payment_status", "Оплата", 12),
                Column.money("total", "Сумма", 12, true), Column.money("vat_total", "в т.ч. НДС", 10, true));
        return tabular("orders-register", "Реестр заказов", cols, true, "Период: " + p.label(),
                data.ordersRegister(p), format);
    }

    public Rendered receivables(Format format) {
        List<Column> cols = List.of(Column.text("number", "Счёт", 13), Column.text("order_number", "Заказ", 13),
                Column.text("client_name", "Клиент", 24), Column.text("issue_date", "Выставлен", 9),
                Column.text("due_date", "Срок оплаты", 9), Column.money("amount", "Сумма", 11, true),
                Column.money("paid_amount", "Оплачено", 11, true), Column.money("outstanding", "Задолженность", 11, true),
                Column.integer("days_overdue", "Просрочка, дн.", 8, false));
        return tabular("receivables", "Дебиторская задолженность", cols, true,
                "на " + LocalDate.now(zone).format(D), data.receivables(), format);
    }

    public Rendered pnl(Period p, Format format) {
        Map<String, Object> d = data.pnl(p);
        BigDecimal revenue = num(d.get("revenue"));
        BigDecimal vat = num(d.get("vat"));
        BigDecimal net = revenue.subtract(vat);
        BigDecimal cost = num(d.get("cost"));
        BigDecimal gross = net.subtract(cost);
        BigDecimal margin = net.signum() == 0 ? BigDecimal.ZERO
                : gross.multiply(BigDecimal.valueOf(100)).divide(net, 1, RoundingMode.HALF_UP);
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("1", "Выручка от реализации (с НДС)", revenue));
        rows.add(row("2", "НДС, начисленный с реализации", vat));
        rows.add(row("3", "Чистая выручка (стр. 1 − стр. 2)", net));
        rows.add(row("4", "Себестоимость реализованных товаров", cost));
        rows.add(row("5", "Валовая прибыль (стр. 3 − стр. 4)", gross));
        rows.add(row("6", "Валовая маржа, %", margin));
        rows.add(row("7", "Количество реализованных заказов", num(d.get("orders"))));
        rows.add(row("8", "Поступило оплат от покупателей", num(d.get("received"))));
        rows.add(row("9", "Закупки у поставщиков (заказы)", num(d.get("purchases"))));
        List<Column> cols = List.of(Column.text("line", "Стр.", 6), Column.text("indicator", "Показатель", 60),
                Column.money("amount", "Сумма, KZT", 20, false));
        return tabular("pnl", "Отчёт о прибылях и убытках (упрощённый, управленческий)", cols, false,
                "Период: " + p.label(), rows, format);
    }

    private static Map<String, Object> row(String line, String indicator, BigDecimal amount) {
        Map<String, Object> m = new HashMap<>();
        m.put("line", line);
        m.put("indicator", indicator);
        m.put("amount", amount);
        return m;
    }

    private Rendered tabular(String code, String title, List<Column> cols, boolean landscape, String subtitle,
                             List<Map<String, Object>> rows, Format format) {
        JasperReport report = tabularCache.computeIfAbsent(code,
                k -> TabularReportBuilder.build(code.replace('-', '_'), title, cols, landscape));
        Map<String, Object> params = new HashMap<>();
        params.put(TabularReportBuilder.P_COMPANY, company.name() + ", БИН " + company.bin());
        params.put(TabularReportBuilder.P_SUBTITLE, subtitle);
        params.put(TabularReportBuilder.P_GENERATED, LocalDateTime.now(zone).format(DateTimeFormatter
                .ofPattern("dd.MM.yyyy HH:mm")) + ", " + CurrentUser.username());
        byte[] bytes = renderer.export(renderer.fill(report, params, TabularReportBuilder.normalize(rows, cols)), format);
        return new Rendered(bytes, code + "_" + LocalDate.now(zone) + "." + format.extension, format);
    }

    private Map<String, Object> companyParams() {
        Map<String, Object> p = new HashMap<>();
        p.put("COMPANY_NAME", company.name());
        p.put("COMPANY_BIN", company.bin());
        p.put("COMPANY_ADDRESS", company.address());
        p.put("COMPANY_BANK", company.bank());
        p.put("COMPANY_IIK", company.iik());
        p.put("COMPANY_BIK", company.bik());
        p.put("COMPANY_KBE", company.kbe());
        p.put("DIRECTOR", company.director());
        p.put("ACCOUNTANT", company.accountant());
        return p;
    }

    private String date(Object v) {
        if (v instanceof Date d) {
            return d.toLocalDate().format(D);
        }
        if (v instanceof java.sql.Timestamp ts) {
            return ts.toInstant().atZone(zone).toLocalDate().format(D);
        }
        return v == null ? "" : String.valueOf(v);
    }

    private static BigDecimal num(Object v) {
        return v == null ? BigDecimal.ZERO : new BigDecimal(v.toString());
    }
}
