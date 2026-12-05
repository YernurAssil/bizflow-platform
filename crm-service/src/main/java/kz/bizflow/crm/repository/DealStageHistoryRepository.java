package kz.bizflow.crm.repository;

import kz.bizflow.crm.domain.DealStageHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DealStageHistoryRepository extends JpaRepository<DealStageHistory, Long> {

    List<DealStageHistory> findByDealIdOrderByChangedAtAsc(Long dealId);
}
