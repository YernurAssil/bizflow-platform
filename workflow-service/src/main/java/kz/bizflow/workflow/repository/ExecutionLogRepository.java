package kz.bizflow.workflow.repository;

import kz.bizflow.workflow.domain.ExecutionLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ExecutionLogRepository extends JpaRepository<ExecutionLog, Long> {

    List<ExecutionLog> findByInstanceIdOrderByIdAsc(Long instanceId);
}
