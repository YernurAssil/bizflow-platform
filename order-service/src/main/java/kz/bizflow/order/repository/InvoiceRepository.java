package kz.bizflow.order.repository;

import kz.bizflow.order.domain.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    Optional<Invoice> findByOrderId(Long orderId);

    List<Invoice> findAllByOrderByIssueDateDescIdDesc();

    @Query(value = "select nextval('orders.invoice_number_seq')", nativeQuery = true)
    long nextNumber();
}
