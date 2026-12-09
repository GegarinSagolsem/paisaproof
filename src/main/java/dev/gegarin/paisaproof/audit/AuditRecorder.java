package dev.gegarin.paisaproof.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class AuditRecorder {

    private static final Logger log = LoggerFactory.getLogger(AuditRecorder.class);

    private final AuditEventRepository repository;

    AuditRecorder(AuditEventRepository repository) {
        this.repository = repository;
    }

    /**
     * Runs after the MySQL transaction commits, so a rolled-back transfer is never audited as done.
     * fallbackExecution covers events published outside a transaction (e.g. a failed login).
     * An audit-store outage is logged but never undoes a committed payment.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void record(AuditEvent event) {
        try {
            repository.save(event);
        } catch (RuntimeException e) {
            log.error("Could not write audit event {} for actor {}", event.type(), event.actorUserId(), e);
        }
    }
}
