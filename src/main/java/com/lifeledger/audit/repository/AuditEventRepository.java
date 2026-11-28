package com.lifeledger.audit.repository;

import com.lifeledger.audit.domain.AuditEvent;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long>, JpaSpecificationExecutor<AuditEvent> {

    /** Filters for {@code GET /admin/audit-events}; each returns null (no filter) for a null argument. */
    final class Filters {

        private Filters() {
        }

        public static Specification<AuditEvent> actor(Long actorId) {
            return actorId == null ? null : (root, q, cb) -> cb.equal(root.get("actorId"), actorId);
        }

        public static Specification<AuditEvent> entityType(String entityType) {
            return entityType == null || entityType.isBlank() ? null
                    : (root, q, cb) -> cb.equal(cb.lower(root.get("entityType")), entityType.trim().toLowerCase());
        }

        public static Specification<AuditEvent> entityId(Long entityId) {
            return entityId == null ? null : (root, q, cb) -> cb.equal(root.get("entityId"), entityId);
        }

        public static Specification<AuditEvent> action(String action) {
            return action == null || action.isBlank() ? null
                    : (root, q, cb) -> cb.equal(root.get("action"), action.trim().toUpperCase());
        }

        public static Specification<AuditEvent> from(Instant from) {
            return from == null ? null : (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("occurredAt"), from);
        }

        public static Specification<AuditEvent> to(Instant to) {
            return to == null ? null : (root, q, cb) -> cb.lessThan(root.get("occurredAt"), to);
        }
    }
}
