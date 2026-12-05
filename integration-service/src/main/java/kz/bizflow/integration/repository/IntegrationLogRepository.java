package kz.bizflow.integration.repository;

import kz.bizflow.integration.domain.IntegrationLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface IntegrationLogRepository extends JpaRepository<IntegrationLog, Long> {

    Page<IntegrationLog> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<IntegrationLog> findByConnectorTypeOrderByCreatedAtDesc(String type, Pageable pageable);

    @Query("select l.connectorType, l.status, count(l) from IntegrationLog l group by l.connectorType, l.status")
    List<Object[]> stats();
}
