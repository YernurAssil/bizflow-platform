package kz.bizflow.workflow.repository;

import kz.bizflow.workflow.domain.ProcessTask;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ProcessTaskRepository extends JpaRepository<ProcessTask, Long> {

    List<ProcessTask> findByStatusAndAssigneeRoleInOrderByCreatedAtAsc(ProcessTask.Status status, Collection<String> roles);

    List<ProcessTask> findByStatusOrderByCreatedAtAsc(ProcessTask.Status status);

    List<ProcessTask> findByInstanceIdOrderByCreatedAtAsc(Long instanceId);

    List<ProcessTask> findByInstanceIdAndStatus(Long instanceId, ProcessTask.Status status);
}
