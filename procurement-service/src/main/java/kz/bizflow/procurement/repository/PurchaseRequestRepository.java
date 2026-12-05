package kz.bizflow.procurement.repository;

import kz.bizflow.procurement.domain.PurchaseRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PurchaseRequestRepository extends JpaRepository<PurchaseRequest, Long> {

    List<PurchaseRequest> findAllByOrderByCreatedAtDesc();

    List<PurchaseRequest> findByStatusOrderByCreatedAtDesc(PurchaseRequest.Status status);

    @Query(value = "select nextval('procurement.request_number_seq')", nativeQuery = true)
    long nextNumber();
}
