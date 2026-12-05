package kz.bizflow.order.repository;

import kz.bizflow.order.domain.Order;
import kz.bizflow.order.domain.OrderStatus;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long>, JpaSpecificationExecutor<Order> {

    Optional<Order> findByChannelAndExternalRef(Order.Channel channel, String externalRef);

    @Query(value = "select nextval('orders.order_number_seq')", nativeQuery = true)
    long nextNumber();

    static Specification<Order> filter(String q, OrderStatus status, Order.PaymentStatus paymentStatus, Long clientId,
                                       Instant from, Instant to) {
        Specification<Order> spec = Specification.where(null);
        if (q != null && !q.isBlank()) {
            String like = "%" + q.trim().toLowerCase() + "%";
            spec = spec.and((r, qq, cb) -> cb.or(cb.like(cb.lower(r.get("number")), like),
                    cb.like(cb.lower(r.get("clientName")), like)));
        }
        if (status != null) {
            spec = spec.and((r, qq, cb) -> cb.equal(r.get("status"), status));
        }
        if (paymentStatus != null) {
            spec = spec.and((r, qq, cb) -> cb.equal(r.get("paymentStatus"), paymentStatus));
        }
        if (clientId != null) {
            spec = spec.and((r, qq, cb) -> cb.equal(r.get("clientId"), clientId));
        }
        if (from != null) {
            spec = spec.and((r, qq, cb) -> cb.greaterThanOrEqualTo(r.get("createdAt"), from));
        }
        if (to != null) {
            spec = spec.and((r, qq, cb) -> cb.lessThan(r.get("createdAt"), to));
        }
        return spec;
    }
}
