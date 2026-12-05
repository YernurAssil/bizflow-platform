package kz.bizflow.crm.repository;

import kz.bizflow.crm.domain.Deal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface DealRepository extends JpaRepository<Deal, Long> {

    List<Deal> findByClientIdOrderByCreatedAtDesc(Long clientId);

    List<Deal> findAllByOrderByUpdatedAtDesc();

    /** Сводка воронки: этап, количество сделок, сумма. */
    @Query("select d.stage, count(d), coalesce(sum(d.amount), 0) from Deal d group by d.stage")
    List<Object[]> funnelSummary();
}
