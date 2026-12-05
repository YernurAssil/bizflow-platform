package kz.bizflow.crm.repository;

import kz.bizflow.crm.domain.Client;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface ClientRepository extends JpaRepository<Client, Long>, JpaSpecificationExecutor<Client> {

    Optional<Client> findByIinBinHash(String hash);

    boolean existsByIinBinHashAndIdNot(String hash, Long id);

    static Specification<Client> filter(String q, Client.Segment segment, Client.Status status) {
        Specification<Client> spec = Specification.where(null);
        if (q != null && !q.isBlank()) {
            String like = "%" + q.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), like),
                    cb.like(cb.lower(root.get("email")), like)));
        }
        if (segment != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("segment"), segment));
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        return spec;
    }
}
