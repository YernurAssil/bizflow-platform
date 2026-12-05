package kz.bizflow.inventory.repository;

import kz.bizflow.inventory.domain.Warehouse;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long> {

    List<Warehouse> findAllByOrderByCodeAsc();

    boolean existsByCodeIgnoreCase(String code);
}
