package dev.gegarin.paisaproof.audit;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface AuditEventRepository extends MongoRepository<AuditEvent, String> {
    List<AuditEvent> findByTypeOrderByAtDesc(String type, Pageable page);
    List<AuditEvent> findAllByOrderByAtDesc(Pageable page);
}
