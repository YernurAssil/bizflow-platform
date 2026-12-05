package kz.bizflow.inventory.repository;

import kz.bizflow.inventory.domain.StockMovement;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long>,
        JpaSpecificationExecutor<StockMovement> {

    static Specification<StockMovement> filter(Long productId, StockMovement.Type type, Long warehouseId,
                                               Instant from, Instant to) {
        Specification<StockMovement> spec = Specification.where(null);
        if (productId != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("productId"), productId));
        }
        if (type != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("type"), type));
        }
        if (warehouseId != null) {
            spec = spec.and((r, q, cb) -> cb.or(cb.equal(r.get("warehouseFromId"), warehouseId),
                    cb.equal(r.get("warehouseToId"), warehouseId)));
        }
        if (from != null) {
            spec = spec.and((r, q, cb) -> cb.greaterThanOrEqualTo(r.get("createdAt"), from));
        }
        if (to != null) {
            spec = spec.and((r, q, cb) -> cb.lessThan(r.get("createdAt"), to));
        }
        return spec;
    }
}
