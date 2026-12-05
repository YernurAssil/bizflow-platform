package kz.bizflow.crm.repository;

import kz.bizflow.crm.domain.Interaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InteractionRepository extends JpaRepository<Interaction, Long> {

    List<Interaction> findByClientIdOrderByOccurredAtDesc(Long clientId);
}
