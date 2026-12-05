package kz.bizflow.report.service;

import kz.bizflow.common.security.CurrentUser;
import kz.bizflow.common.web.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Адаптивная система KPI. Пользователь сам выбирает показатели из библиотеки метрик, задаёт период,
 * целевое значение и направление («больше — лучше» или «меньше — лучше»). Значения вычисляются
 * по данным системы за текущий и предыдущий период, что позволяет видеть динамику.
 */
@Service
public class KpiService {

    /** Библиотека метрик: SQL возвращает одно число; :from и :to — границы периода. */
    public enum Metric {
        REVENUE("Выручка (с НДС)", false, """
                select coalesce(sum(total), 0) from orders.orders
                where status in ('CONFIRMED', 'SHIPPED', 'COMPLETED') and created_at >= :from and created_at < :to"""),
        ORDERS_COUNT("Количество заказов", false, """
                select count(*) from orders.orders
                where status in ('CONFIRMED', 'SHIPPED', 'COMPLETED') and created_at >= :from and created_at < :to"""),
        AVG_ORDER_VALUE("Средний чек", false, """
                select coalesce(avg(total), 0) from orders.orders
                where status in ('CONFIRMED', 'SHIPPED', 'COMPLETED') and created_at >= :from and created_at < :to"""),
        GROSS_MARGIN_PCT("Валовая маржа, %", false, """
                select case when sum(total - vat_total) > 0
                            then (sum(total - vat_total) - sum(cost_total)) * 100 / sum(total - vat_total) else 0 end
                from orders.orders
                where status in ('CONFIRMED', 'SHIPPED', 'COMPLETED') and created_at >= :from and created_at < :to"""),
        NEW_CLIENTS("Новые клиенты", false, """
                select count(*) from crm.clients where created_at >= :from and created_at < :to"""),
        DEAL_CONVERSION_PCT("Конверсия сделок, %", false, """
                select case when count(*) > 0 then 100.0 * count(*) filter (where stage = 'WON') / count(*) else 0 end
                from crm.deals where stage in ('WON', 'LOST') and closed_at >= :from and closed_at < :to"""),
        ORDER_CYCLE_HOURS("Среднее время от создания до отгрузки, ч", false, """
                select coalesce(avg(extract(epoch from (shipped_at - created_at)) / 3600), 0) from orders.orders
                where shipped_at >= :from and shipped_at < :to"""),
        OVERDUE_RECEIVABLES("Просроченная дебиторская задолженность", true, """
                select coalesce(sum(amount - paid_amount), 0) from orders.invoices
                where status in ('ISSUED', 'PARTIALLY_PAID') and due_date < current_date"""),
        STOCK_VALUE("Стоимость запасов", true, """
                select coalesce(sum(s.quantity * p.purchase_price), 0)
                from inventory.stock s join inventory.products p on p.id = s.product_id"""),
        LOW_STOCK_ITEMS("Позиции ниже минимального остатка", true, """
                select count(*) from inventory.products p
                where p.active and p.min_stock > 0 and coalesce((select sum(s.quantity - s.reserved)
                      from inventory.stock s where s.product_id = p.id), 0) <= p.min_stock"""),
        PURCHASE_SPEND("Закупки у поставщиков", false, """
                select coalesce(sum(total), 0) from procurement.purchase_orders
                where status <> 'CANCELLED' and created_at >= :from and created_at < :to"""),
        AUTOMATION_PCT("Доля процессов без ручного вмешательства, %", false, """
                select case when count(*) > 0 then 100.0 * count(*) filter (where i.status = 'COMPLETED'
                       and not exists (select 1 from workflow.process_tasks t where t.instance_id = i.id)) / count(*)
                       else 0 end
                from workflow.process_instances i
                where i.status in ('COMPLETED', 'FAILED', 'CANCELLED') and i.started_at >= :from and i.started_at < :to""");

        public final String title;
        /** Мгновенный снимок (не зависит от периода). */
        public final boolean snapshot;
        final String sql;

        Metric(String title, boolean snapshot, String sql) {
            this.title = title;
            this.snapshot = snapshot;
            this.sql = sql;
        }
    }

    public record KpiDefinition(Long id, String code, String name, Metric metric, Period.Kind period, BigDecimal target,
                                String unit, boolean higherIsBetter, boolean active, int sortOrder) {
    }

    public record KpiValue(KpiDefinition definition, BigDecimal value, BigDecimal previous, BigDecimal changePct,
                           BigDecimal targetProgressPct, String status, String periodLabel) {
    }

    private static final Set<String> PERIODS = Set.of("DAY", "WEEK", "MONTH", "QUARTER", "YEAR");

    private final NamedParameterJdbcTemplate jdbc;
    private final ZoneId zone;

    public KpiService(NamedParameterJdbcTemplate jdbc, @Value("${bizflow.timezone:Asia/Almaty}") String zone) {
        this.jdbc = jdbc;
        this.zone = ZoneId.of(zone);
    }

    public List<KpiDefinition> definitions() {
        return jdbc.query("select * from reporting.kpi_definitions order by sort_order, id", (rs, i) ->
                new KpiDefinition(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                        Metric.valueOf(rs.getString("metric")), Period.Kind.valueOf(rs.getString("period")),
                        rs.getBigDecimal("target"), rs.getString("unit"), rs.getBoolean("higher_is_better"),
                        rs.getBoolean("active"), rs.getInt("sort_order")));
    }

    public KpiDefinition save(Long id, KpiDefinition d) {
        if (d.code() == null || !d.code().matches("^[A-Z0-9_]{2,50}$")) {
            throw ApiException.badRequest("Код KPI: 2–50 символов A–Z, 0–9, _");
        }
        if (d.metric() == null || d.period() == null || !PERIODS.contains(d.period().name())) {
            throw ApiException.badRequest("Укажите метрику и период");
        }
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("code", d.code()).addValue("name", d.name()).addValue("metric", d.metric().name())
                .addValue("period", d.period().name()).addValue("target", d.target()).addValue("unit", d.unit())
                .addValue("hib", d.higherIsBetter()).addValue("active", d.active()).addValue("sort", d.sortOrder())
                .addValue("by", CurrentUser.username()).addValue("id", id);
        if (id == null) {
            jdbc.update("""
                    insert into reporting.kpi_definitions (code, name, metric, period, target, unit, higher_is_better,
                        active, sort_order, updated_by)
                    values (:code, :name, :metric, :period, :target, :unit, :hib, :active, :sort, :by)""", p);
        } else {
            int n = jdbc.update("""
                    update reporting.kpi_definitions set code = :code, name = :name, metric = :metric, period = :period,
                        target = :target, unit = :unit, higher_is_better = :hib, active = :active, sort_order = :sort,
                        updated_by = :by, updated_at = now()
                    where id = :id""", p);
            if (n == 0) {
                throw ApiException.notFound("KPI", id);
            }
        }
        return definitions().stream().filter(k -> k.code().equals(d.code())).findFirst().orElseThrow();
    }

    public void delete(Long id) {
        jdbc.update("delete from reporting.kpi_definitions where id = :id", Map.of("id", id));
    }

    public List<KpiValue> evaluate() {
        LocalDate today = LocalDate.now(zone);
        return definitions().stream().filter(KpiDefinition::active).map(d -> evaluate(d, today)).toList();
    }

    KpiValue evaluate(KpiDefinition d, LocalDate today) {
        Period cur = Period.current(d.period(), zone, today);
        BigDecimal value = compute(d.metric(), cur);
        BigDecimal prev = d.metric().snapshot ? null : compute(d.metric(), Period.previous(d.period(), zone, today));
        BigDecimal change = prev == null || prev.signum() == 0 ? null
                : value.subtract(prev).multiply(BigDecimal.valueOf(100)).divide(prev.abs(), 1, RoundingMode.HALF_UP);
        BigDecimal progress = null;
        String status = "NEUTRAL";
        if (d.target() != null) {
            if (d.higherIsBetter()) {
                progress = d.target().signum() == 0 ? null
                        : value.multiply(BigDecimal.valueOf(100)).divide(d.target(), 1, RoundingMode.HALF_UP);
                status = value.compareTo(d.target()) >= 0 ? "GOOD"
                        : progress != null && progress.compareTo(BigDecimal.valueOf(70)) >= 0 ? "WARN" : "BAD";
            } else {
                status = value.compareTo(d.target()) <= 0 ? "GOOD"
                        : value.compareTo(d.target().multiply(new BigDecimal("1.3"))) <= 0 ? "WARN" : "BAD";
                progress = value.signum() == 0 ? BigDecimal.valueOf(100)
                        : d.target().multiply(BigDecimal.valueOf(100)).divide(value, 1, RoundingMode.HALF_UP);
            }
        }
        return new KpiValue(d, value, prev, change, progress, status, d.metric().snapshot ? "текущее значение" : cur.label());
    }

    BigDecimal compute(Metric metric, Period p) {
        BigDecimal v = jdbc.queryForObject(metric.sql, new MapSqlParameterSource()
                .addValue("from", Timestamp.from(p.from())).addValue("to", Timestamp.from(p.to())), BigDecimal.class);
        return v == null ? BigDecimal.ZERO : v.setScale(2, RoundingMode.HALF_UP);
    }
}
