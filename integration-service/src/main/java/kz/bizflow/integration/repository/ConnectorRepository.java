package kz.bizflow.integration.repository;

import kz.bizflow.integration.domain.Connector;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConnectorRepository extends JpaRepository<Connector, Long> {

    Optional<Connector> findByType(Connector.Type type);

    List<Connector> findAllByOrderByIdAsc();
}
