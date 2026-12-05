package kz.bizflow.report.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.report.jasper.JasperRenderer.Format;
import kz.bizflow.report.service.KpiService;
import kz.bizflow.report.service.KpiService.KpiDefinition;
import kz.bizflow.report.service.KpiService.KpiValue;
import kz.bizflow.report.service.Period;
import kz.bizflow.report.service.ReportDataService;
import kz.bizflow.report.service.ReportService;
import kz.bizflow.report.service.ReportService.Rendered;
import kz.bizflow.report.service.ReportService.ReportInfo;
import kz.bizflow.report.service.RoiCalculator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@Tag(name = "Отчёты, KPI-дашборд, ROI")
public class ReportController {

    private final ReportService reports;
    private final ReportDataService data;
    private final KpiService kpi;
    private final RoiCalculator roi;
    private final JdbcTemplate jdbc;
    private final ZoneId zone;

    public ReportController(ReportService reports, ReportDataService data, KpiService kpi, RoiCalculator roi,
                            JdbcTemplate jdbc, @Value("${bizflow.timezone:Asia/Almaty}") String zone) {
        this.reports = reports;
        this.data = data;
        this.kpi = kpi;
        this.roi = roi;
        this.jdbc = jdbc;
        this.zone = ZoneId.of(zone);
    }

    // ------------------------------ каталог и формирование отчётов ------------------------------

    @GetMapping("/api/reports")
    @PreAuthorize("hasAuthority('REPORT_READ') or hasAuthority('ORDER_READ')")
    public List<ReportInfo> catalog() {
        return ReportService.CATALOG;
    }

    @Operation(summary = "Счёт на оплату (PDF)")
    @GetMapping("/api/reports/invoice/{invoiceId}")
    @PreAuthorize("hasAuthority('ORDER_READ')")
    public ResponseEntity<byte[]> invoice(@PathVariable Long invoiceId) {
        return file(reports.invoice(invoiceId));
    }

    @Operation(summary = "Накладная на отпуск запасов З-2 (PDF)")
    @GetMapping("/api/reports/waybill/{orderId}")
    @PreAuthorize("hasAuthority('ORDER_READ')")
    public ResponseEntity<byte[]> waybill(@PathVariable Long orderId) {
        return file(reports.waybill(orderId));
    }

    @GetMapping("/api/reports/stock-balance")
    @PreAuthorize("hasAuthority('REPORT_READ') or hasAuthority('INVENTORY_READ')")
    public ResponseEntity<byte[]> stockBalance(@RequestParam(required = false) Long warehouseId,
                                               @RequestParam(defaultValue = "pdf") String format) {
        return file(reports.stockBalance(warehouseId, Format.parse(format)));
    }

    @GetMapping("/api/reports/stock-turnover")
    @PreAuthorize("hasAuthority('REPORT_READ') or hasAuthority('INVENTORY_READ')")
    public ResponseEntity<byte[]> stockTurnover(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                @RequestParam(required = false) Long warehouseId,
                                                @RequestParam(defaultValue = "pdf") String format) {
        return file(reports.stockTurnover(period(from, to), warehouseId, Format.parse(format)));
    }

    @GetMapping("/api/reports/sales-by-product")
    @PreAuthorize("hasAuthority('REPORT_READ')")
    public ResponseEntity<byte[]> sales(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                        @RequestParam(defaultValue = "pdf") String format) {
        return file(reports.salesByProduct(period(from, to), Format.parse(format)));
    }

    @GetMapping("/api/reports/orders-register")
    @PreAuthorize("hasAuthority('REPORT_READ')")
    public ResponseEntity<byte[]> ordersRegister(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                 @RequestParam(defaultValue = "pdf") String format) {
        return file(reports.ordersRegister(period(from, to), Format.parse(format)));
    }

    @GetMapping("/api/reports/receivables")
    @PreAuthorize("hasAuthority('REPORT_READ')")
    public ResponseEntity<byte[]> receivables(@RequestParam(defaultValue = "pdf") String format) {
        return file(reports.receivables(Format.parse(format)));
    }

    @GetMapping("/api/reports/pnl")
    @PreAuthorize("hasAuthority('REPORT_READ')")
    public ResponseEntity<byte[]> pnl(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                      @RequestParam(defaultValue = "pdf") String format) {
        return file(reports.pnl(period(from, to), Format.parse(format)));
    }

    // ------------------------------ шаблоны печатных форм ------------------------------

    @GetMapping("/api/reports/templates")
    @PreAuthorize("hasAuthority('REPORT_READ')")
    public List<Map<String, Object>> templates() {
        return reports.templates();
    }

    @Operation(summary = "Скачать действующий шаблон .jrxml для редактирования в Jaspersoft Studio")
    @GetMapping("/api/reports/templates/{code}/download")
    @PreAuthorize("hasAuthority('REPORT_ADMIN')")
    public ResponseEntity<byte[]> downloadTemplate(@PathVariable String code) {
        String path = switch (code) {
            case "INVOICE" -> "reports/invoice.jrxml";
            case "WAYBILL" -> "reports/waybill.jrxml";
            default -> throw ApiException.badRequest("Неизвестный шаблон");
        };
        byte[] body = reports.template(code, path).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(code.toLowerCase() + ".jrxml").build().toString())
                .contentType(MediaType.APPLICATION_XML).body(body);
    }

    @Operation(summary = "Загрузить пользовательский шаблон (проверяется компиляцией)")
    @PostMapping(value = "/api/reports/templates/{code}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('REPORT_ADMIN')")
    public List<Map<String, Object>> uploadTemplate(@PathVariable String code, @RequestPart("file") MultipartFile file)
            throws IOException {
        if (file.isEmpty() || file.getOriginalFilename() == null || !file.getOriginalFilename().endsWith(".jrxml")) {
            throw ApiException.badRequest("Ожидается файл шаблона .jrxml");
        }
        reports.saveTemplate(code, new String(file.getBytes(), StandardCharsets.UTF_8));
        return reports.templates();
    }

    @DeleteMapping("/api/reports/templates/{code}")
    @PreAuthorize("hasAuthority('REPORT_ADMIN')")
    public List<Map<String, Object>> resetTemplate(@PathVariable String code) {
        reports.resetTemplate(code);
        return reports.templates();
    }

    // ------------------------------ дашборд и KPI ------------------------------

    @Operation(summary = "Данные дашборда: KPI, продажи по дням, топ-товары, воронка, низкие остатки")
    @GetMapping("/api/dashboard")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Object> dashboard(@RequestParam(defaultValue = "30") int days) {
        int d = Math.max(7, Math.min(days, 365));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kpis", kpi.evaluate());
        result.put("salesByDay", data.salesByDay(d));
        result.put("topProducts", data.topProducts(d, 5));
        result.put("ordersByStatus", data.ordersByStatus());
        result.put("funnel", data.funnel());
        result.put("lowStock", data.lowStock(5));
        result.put("openTasks", data.openTasks());
        return result;
    }

    @GetMapping("/api/kpi")
    @PreAuthorize("isAuthenticated()")
    public List<KpiDefinition> kpiDefinitions() {
        return kpi.definitions();
    }

    @GetMapping("/api/kpi/values")
    @PreAuthorize("isAuthenticated()")
    public List<KpiValue> kpiValues() {
        return kpi.evaluate();
    }

    @GetMapping("/api/kpi/metrics")
    @PreAuthorize("isAuthenticated()")
    public List<Map<String, Object>> metrics() {
        return java.util.Arrays.stream(KpiService.Metric.values())
                .map(m -> Map.<String, Object>of("code", m.name(), "name", m.title, "snapshot", m.snapshot)).toList();
    }

    @PostMapping("/api/kpi")
    @PreAuthorize("hasAuthority('REPORT_ADMIN')")
    public KpiDefinition createKpi(@RequestBody KpiDefinition d) {
        return kpi.save(null, d);
    }

    @PutMapping("/api/kpi/{id}")
    @PreAuthorize("hasAuthority('REPORT_ADMIN')")
    public KpiDefinition updateKpi(@PathVariable Long id, @RequestBody KpiDefinition d) {
        return kpi.save(id, d);
    }

    @DeleteMapping("/api/kpi/{id}")
    @PreAuthorize("hasAuthority('REPORT_ADMIN')")
    public ResponseEntity<Void> deleteKpi(@PathVariable Long id) {
        kpi.delete(id);
        return ResponseEntity.noContent().build();
    }

    // ------------------------------ ROI ------------------------------

    @Operation(summary = "Расчёт ROI, срока окупаемости и NPV внедрения системы")
    @PostMapping("/api/roi/calculate")
    @PreAuthorize("isAuthenticated()")
    public RoiCalculator.Result calculateRoi(@Valid @RequestBody RoiCalculator.Input input) {
        return roi.calculate(input);
    }

    @Operation(summary = "Фактические данные системы для предзаполнения модели ROI")
    @GetMapping("/api/roi/baseline")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Object> baseline() {
        BigDecimal revenue = jdbc.queryForObject("""
                select coalesce(sum(total), 0) from orders.orders
                where status in ('CONFIRMED', 'SHIPPED', 'COMPLETED') and created_at >= now() - interval '30 days'""",
                BigDecimal.class);
        BigDecimal stock = jdbc.queryForObject("""
                select coalesce(sum(s.quantity * p.purchase_price), 0)
                from inventory.stock s join inventory.products p on p.id = s.product_id""", BigDecimal.class);
        Long users = jdbc.queryForObject("select count(*) from auth.users where active", Long.class);
        return Map.of("monthlyRevenue", revenue == null ? BigDecimal.ZERO : revenue,
                "inventoryValue", stock == null ? BigDecimal.ZERO : stock,
                "employees", users == null ? 1 : users);
    }

    private Period period(LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(zone);
        LocalDate f = from != null ? from : today.withDayOfMonth(1);
        LocalDate t = to != null ? to : today;
        if (t.isBefore(f)) {
            throw ApiException.badRequest("Дата окончания раньше даты начала");
        }
        return Period.of(f, t, zone);
    }

    private static ResponseEntity<byte[]> file(Rendered r) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(r.fileName(), StandardCharsets.UTF_8).build().toString())
                .contentType(r.format().mediaType())
                .body(r.content());
    }
}
