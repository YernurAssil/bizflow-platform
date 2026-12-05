package kz.bizflow.procurement.repository;

import kz.bizflow.procurement.domain.PurchaseOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {

    List<PurchaseOrder> findAllByOrderByCreatedAtDesc();

    @Query(value = "select nextval('procurement.po_number_seq')", nativeQuery = true)
    long nextNumber();
}
