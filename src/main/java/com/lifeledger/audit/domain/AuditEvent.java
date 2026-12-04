package com.lifeledger.audit.domain;

import com.lifeledger.audit.AuditableEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** One row of the insert-only audit trail; never updated or deleted by the application. */
@Getter
@Entity
@Immutable
@Table(name = "audit_events")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "actor_id")
    private Long actorId;

    @Column(nullable = false, length = 64)
    private String action;

    @Column(name = "entity_type", nullable = false, length = 64)
    private String entityType;

    @Column(name = "entity_id")
    private Long entityId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> details = new HashMap<>();

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    public static AuditEvent from(AuditableEvent event) {
        AuditEvent row = new AuditEvent();
        row.actorId = event.actorId();
        row.action = event.action();
        row.entityType = event.entityType();
        row.entityId = event.entityId();
        row.details = new HashMap<>(event.details());
        row.occurredAt = event.occurredAt();
        return row;
    }
}
