package dev.gegarin.paisaproof.audit;

import java.time.Instant;
import java.util.Map;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * An append-only audit record, kept in MongoDB because each event type carries different details.
 * Published as a Spring event and saved only after the business transaction commits.
 */
@Document("audit_events")
public record AuditEvent(
        @Id String id,
        @Indexed String type,
        @Indexed Long actorUserId,
        Map<String, Object> details,
        @Indexed Instant at) {

    public static AuditEvent of(String type, Long actorUserId, Map<String, Object> details) {
        return new AuditEvent(null, type, actorUserId, details, Instant.now());
    }
}
