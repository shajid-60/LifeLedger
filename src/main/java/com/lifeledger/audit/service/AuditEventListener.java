package com.lifeledger.audit.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.audit.domain.AuditEvent;
import com.lifeledger.audit.repository.AuditEventRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Observer pattern: stores every {@link AuditableEvent} that M1, M2 and M3 services publish.
 *
 * <ul>
 *   <li>Runs only after the publishing transaction commits, so a rolled-back change leaves no
 *       audit row ({@code fallbackExecution} covers events published outside a transaction).</li>
 *   <li>Writes in its own transaction: the publisher's may be read-only (e.g. login).</li>
 *   <li>A failure here is logged and never turns a successful request into an error.</li>
 * </ul>
 */
@Slf4j
@Component
public class AuditEventListener {

    private final AuditEventRepository repository;

    public AuditEventListener(AuditEventRepository repository) {
        this.repository = repository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(AuditableEvent event) {
        try {
            repository.save(AuditEvent.from(event));
        } catch (RuntimeException e) {
            log.error("Could not store audit event {} {} {}", event.action(), event.entityType(), event.entityId(), e);
        }
    }
}
