package kz.bizflow.inventory.repository;

import kz.bizflow.inventory.domain.Stocktake;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface StocktakeRepository extends JpaRepository<Stocktake, Long> {

    List<Stocktake> findAllByOrderByCreatedAtDesc();

    @Query(value = "select nextval('inventory.stocktake_number_seq')", nativeQuery = true)
    long nextNumber();
}
