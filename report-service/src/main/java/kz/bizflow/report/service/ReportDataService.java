package kz.bizflow.report.service;

import kz.bizflow.common.web.ApiException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;

/**
 * Аналитические выборки для отчётов и дашборда. Данные читаются напрямую из схем бизнес-сервисов
 * общей БД (read-side, CQRS): это исключает каскад сетевых вызовов при агрегировании и формировании отчётов.
 * Все запросы параметризованы (защита от SQL-инъекций).
 */
@Service
public class ReportDataService {

    static final String SOLD = "('CONFIRMED', 'SHIPPED', 'COMPLETED')";

    private final NamedParameterJdbcTemplate jdbc;

    public ReportDataService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static MapSqlParameterSource period(Period p) {
        return new MapSqlParameterSource()
                .addValue("from", Timestamp.from(p.from()))
                .addValue("to", Timestamp.from(p.to()));
    }

    // ---------------------------- печатные формы ----------------------------

    public Map<String, Object> invoice(Long invoiceId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                select i.id, i.number, i.amount, i.vat_amount, i.issue_date, i.due_date, i.client_name,
                       o.id as order_id, o.number as order_number, o.vat_rate
                from orders.invoices i join orders.orders o on o.id = i.order_id
                where i.id = :id""", Map.of("id", invoiceId));
        if (rows.isEmpty()) {
            throw ApiException.notFound("Счёт", invoiceId);
        }
        return rows.get(0);
    }

    public Map<String, Object> order(Long orderId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                select o.id, o.number, o.client_name, o.total, o.vat_total, o.vat_rate, o.status, o.created_at,
                       o.shipped_at, w.name as warehouse
                from orders.orders o left join inventory.warehouses w on w.id = o.warehouse_id
                where o.id = :id""", Map.of("id", orderId));
        if (rows.isEmpty()) {
            throw ApiException.notFound("Заказ", orderId);
        }
        return rows.get(0);
    }

    public List<Map<String, Object>> orderItems(Long orderId) {
        return jdbc.queryForList("""
                select row_number() over (order by id) as row_num, sku, name, unit, quantity, price, line_total,
                       vat_amount
                from orders.order_items where order_id = :id order by id""", Map.of("id", orderId));
    }

    // ---------------------------- аналитические отчёты ----------------------------

    public List<Map<String, Object>> stockBalance(Long warehouseId) {
        return jdbc.queryForList("""
                select p.sku, p.name, p.unit, w.name as warehouse, s.quantity, s.reserved,
                       s.quantity - s.reserved as available, p.min_stock, p.purchase_price as cost,
                       round(s.quantity * p.purchase_price, 2) as stock_value
                from inventory.stock s
                join inventory.products p on p.id = s.product_id
                join inventory.warehouses w on w.id = s.warehouse_id
                where (cast(:wh as bigint) is null or s.warehouse_id = :wh) and s.quantity <> 0
                order by p.name, w.name""", new MapSqlParameterSource("wh", warehouseId));
    }

    /** Оборотная ведомость: остаток на начало, приход, расход, остаток на конец периода. */
    public List<Map<String, Object>> stockTurnover(Period p, Long warehouseId) {
        return jdbc.queryForList("""
                with m as (
                    select product_id, created_at,
                           case when warehouse_to_id is not null
                                     and (cast(:wh as bigint) is null or warehouse_to_id = :wh) then quantity else 0 end as qty_in,
                           case when warehouse_from_id is not null
                                     and (cast(:wh as bigint) is null or warehouse_from_id = :wh) then quantity else 0 end as qty_out
                    from inventory.stock_movements
                    where created_at < :to
                      and not (type = 'TRANSFER' and cast(:wh as bigint) is null)
                )
                select p.sku, p.name, p.unit,
                       coalesce(sum(case when m.created_at < :from then m.qty_in - m.qty_out end), 0) as opening,
                       coalesce(sum(case when m.created_at >= :from then m.qty_in end), 0) as receipts,
                       coalesce(sum(case when m.created_at >= :from then m.qty_out end), 0) as issues,
                       coalesce(sum(m.qty_in - m.qty_out), 0) as closing,
                       round(coalesce(sum(m.qty_in - m.qty_out), 0) * p.purchase_price, 2) as closing_value
                from inventory.products p
                join m on m.product_id = p.id
                group by p.id, p.sku, p.name, p.unit, p.purchase_price
                order by p.name""", period(p).addValue("wh", warehouseId));
    }

    public List<Map<String, Object>> salesByProduct(Period p) {
        return jdbc.queryForList("""
                select i.sku, i.name, i.unit, count(distinct o.id) as orders, sum(i.quantity) as quantity,
                       sum(i.line_total) as revenue, sum(i.vat_amount) as vat,
                       round(sum(i.cost_price * i.quantity), 2) as cost,
                       sum(i.line_total - i.vat_amount) - round(sum(i.cost_price * i.quantity), 2) as gross_profit,
                       case when sum(i.line_total - i.vat_amount) > 0
                            then round((sum(i.line_total - i.vat_amount) - sum(i.cost_price * i.quantity)) * 100
                                       / sum(i.line_total - i.vat_amount), 1)
                            else 0 end as margin_pct
                from orders.order_items i join orders.orders o on o.id = i.order_id
                where o.status in """ + SOLD + """
                  and o.created_at >= :from and o.created_at < :to
                group by i.sku, i.name, i.unit
                order by revenue desc""", period(p));
    }

    public List<Map<String, Object>> ordersRegister(Period p) {
        return jdbc.queryForList("""
                select o.number, o.created_at, o.client_name, o.channel, o.status, o.payment_status,
                       o.total, o.vat_total, o.created_by
                from orders.orders o
                where o.created_at >= :from and o.created_at < :to
                order by o.created_at""", period(p));
    }

    public List<Map<String, Object>> receivables() {
        return jdbc.queryForList("""
                select i.number, o.number as order_number, i.client_name, i.issue_date, i.due_date, i.amount,
                       i.paid_amount, i.amount - i.paid_amount as outstanding,
                       greatest(current_date - i.due_date, 0) as days_overdue
                from orders.invoices i join orders.orders o on o.id = i.order_id
                where i.status in ('ISSUED', 'PARTIALLY_PAID')
                order by days_overdue desc, i.due_date""", Map.of());
    }

    /** Упрощённый отчёт о прибылях и убытках (управленческий). */
    public Map<String, Object> pnl(Period p) {
        Map<String, Object> sales = jdbc.queryForMap("""
                select coalesce(sum(total), 0) as revenue, coalesce(sum(vat_total), 0) as vat,
                       coalesce(sum(cost_total), 0) as cost, count(*) as orders
                from orders.orders
                where status in """ + SOLD + " and created_at >= :from and created_at < :to", period(p));
        Map<String, Object> payments = jdbc.queryForMap("""
                select coalesce(sum(amount), 0) as received from orders.payments
                where paid_at >= :from and paid_at < :to""", period(p));
        Map<String, Object> purchases = jdbc.queryForMap("""
                select coalesce(sum(total), 0) as purchases from procurement.purchase_orders
                where status <> 'CANCELLED' and created_at >= :from and created_at < :to""", period(p));
        Map<String, Object> result = new java.util.HashMap<>(sales);
        result.putAll(payments);
        result.putAll(purchases);
        return result;
    }

    // ---------------------------- дашборд ----------------------------

    public List<Map<String, Object>> salesByDay(int days) {
        return jdbc.queryForList("""
                select d::date as day, coalesce(sum(o.total), 0) as revenue, count(o.id) as orders
                from generate_series(current_date - (:days - 1), current_date, interval '1 day') d
                left join orders.orders o on o.created_at >= d and o.created_at < d + interval '1 day'
                     and o.status in """ + SOLD + """
                group by d order by d""", Map.of("days", days));
    }

    public List<Map<String, Object>> topProducts(int days, int limit) {
        return jdbc.queryForList("""
                select i.name, sum(i.quantity) as quantity, sum(i.line_total) as revenue
                from orders.order_items i join orders.orders o on o.id = i.order_id
                where o.status in """ + SOLD + """
                  and o.created_at >= current_date - :days
                group by i.name order by revenue desc limit :limit""", Map.of("days", days, "limit", limit));
    }

    public List<Map<String, Object>> ordersByStatus() {
        return jdbc.queryForList("select status, count(*) as count from orders.orders group by status order by count desc",
                Map.of());
    }

    public List<Map<String, Object>> funnel() {
        return jdbc.queryForList("""
                select stage, count(*) as count, coalesce(sum(amount), 0) as amount
                from crm.deals group by stage""", Map.of());
    }

    public List<Map<String, Object>> lowStock(int limit) {
        return jdbc.queryForList("""
                select p.sku, p.name, p.unit, p.min_stock,
                       coalesce((select sum(s.quantity - s.reserved) from inventory.stock s where s.product_id = p.id), 0) as available
                from inventory.products p
                where p.active and p.min_stock > 0
                  and coalesce((select sum(s.quantity - s.reserved) from inventory.stock s where s.product_id = p.id), 0) <= p.min_stock
                order by available limit :limit""", Map.of("limit", limit));
    }

    public long openTasks() {
        Long n = jdbc.queryForObject("select count(*) from workflow.process_tasks where status = 'OPEN'", Map.of(), Long.class);
        return n == null ? 0 : n;
    }
}
