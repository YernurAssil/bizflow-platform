package kz.bizflow.workflow.repository;

import kz.bizflow.workflow.domain.ProcessDefinition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProcessDefinitionRepository extends JpaRepository<ProcessDefinition, Long> {

    List<ProcessDefinition> findByTriggerEventAndActiveTrue(String triggerEvent);

    List<ProcessDefinition> findAllByOrderByNameAsc();

    boolean existsByCodeIgnoreCase(String code);
}
