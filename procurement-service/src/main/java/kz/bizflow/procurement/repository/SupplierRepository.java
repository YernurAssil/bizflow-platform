package kz.bizflow.procurement.repository;

import kz.bizflow.procurement.domain.Supplier;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SupplierRepository extends JpaRepository<Supplier, Long> {

    List<Supplier> findAllByOrderByNameAsc();

    Optional<Supplier> findByBinHash(String binHash);
}
