package kz.bizflow.inventory.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import kz.bizflow.common.jpa.BaseEntity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Документ инвентаризации склада. */
@Entity
@Table(name = "stocktakes")
public class Stocktake extends BaseEntity {

    public enum Status { DRAFT, COMPLETED, CANCELLED }

    @Column(nullable = false, unique = true)
    private String number;

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.DRAFT;

    private String comment;

    @Column(name = "completed_at")
    private Instant completedAt;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "stocktake_id", nullable = false)
    @OrderBy("id")
    private List<StocktakeLine> lines = new ArrayList<>();

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public Long getWarehouseId() { return warehouseId; }
    public void setWarehouseId(Long warehouseId) { this.warehouseId = warehouseId; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public List<StocktakeLine> getLines() { return lines; }
}
