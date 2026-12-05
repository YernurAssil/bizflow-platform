package kz.bizflow.auth.repository;

import kz.bizflow.auth.domain.AuthAudit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthAuditRepository extends JpaRepository<AuthAudit, Long> {

    Page<AuthAudit> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
