package kz.bizflow.workflow.repository;

import kz.bizflow.workflow.domain.ProcessInstance;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface ProcessInstanceRepository extends JpaRepository<ProcessInstance, Long> {

    boolean existsByDefinitionIdAndTriggerEventId(Long definitionId, String triggerEventId);

    List<ProcessInstance> findByBusinessKeyAndStatus(String businessKey, ProcessInstance.Status status);

    Page<ProcessInstance> findByStatus(ProcessInstance.Status status, Pageable pageable);

    Page<ProcessInstance> findByDefinitionId(Long definitionId, Pageable pageable);

    @Query("select i.id from ProcessInstance i where i.status = 'WAITING' and i.wakeAt is not null and i.wakeAt <= :now")
    List<Long> findDueForWakeUp(@Param("now") Instant now);

    @Query("select i.status, count(i) from ProcessInstance i group by i.status")
    List<Object[]> countByStatus();
}
