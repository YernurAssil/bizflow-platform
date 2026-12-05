package kz.bizflow.order.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Жизненный цикл заказа (конечный автомат).
 * <pre>
 * DRAFT ──► PENDING_APPROVAL ──► CONFIRMED ──► SHIPPED ──► COMPLETED
 *   │              │                 │
 *   └──────────────┴─────────────────┴──► CANCELLED
 * </pre>
 * COMPLETED наступает автоматически, когда заказ отгружен и полностью оплачен.
 */
public enum OrderStatus {
    DRAFT, PENDING_APPROVAL, CONFIRMED, SHIPPED, COMPLETED, CANCELLED;

    public Set<OrderStatus> allowedTargets() {
        return switch (this) {
            case DRAFT -> EnumSet.of(PENDING_APPROVAL, CONFIRMED, CANCELLED);
            case PENDING_APPROVAL -> EnumSet.of(CONFIRMED, CANCELLED, DRAFT);
            case CONFIRMED -> EnumSet.of(SHIPPED, CANCELLED);
            case SHIPPED -> EnumSet.of(COMPLETED);
            case COMPLETED, CANCELLED -> EnumSet.noneOf(OrderStatus.class);
        };
    }

    public boolean canMoveTo(OrderStatus target) {
        return allowedTargets().contains(target);
    }

    /** Состояния, в которых товар зарезервирован на складе. */
    public boolean holdsReservation() {
        return this == CONFIRMED;
    }

    public boolean isEditable() {
        return this == DRAFT;
    }
}
