package com.lifeledger.audit.dto;

import com.lifeledger.audit.domain.AuditEvent;

import java.time.Instant;
import java.util.Map;

/** @param actorEmail null for system actions or deleted users */
public record AuditEventResponse(Long id, Long actorId, String actorEmail, String action, String entityType,
                                 Long entityId, Map<String, Object> details, Instant occurredAt) {

    public static AuditEventResponse of(AuditEvent event, String actorEmail) {
        return new AuditEventResponse(event.getId(), event.getActorId(), actorEmail, event.getAction(),
                event.getEntityType(), event.getEntityId(), event.getDetails(), event.getOccurredAt());
    }
}
