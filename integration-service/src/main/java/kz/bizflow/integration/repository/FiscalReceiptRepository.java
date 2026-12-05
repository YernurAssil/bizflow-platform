package kz.bizflow.integration.repository;

import kz.bizflow.integration.domain.FiscalReceipt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FiscalReceiptRepository extends JpaRepository<FiscalReceipt, Long> {

    List<FiscalReceipt> findTop100ByOrderByCreatedAtDesc();

    boolean existsByInvoiceNumberAndAmountAndStatusIn(String invoiceNumber, java.math.BigDecimal amount,
                                                       List<String> statuses);
}
