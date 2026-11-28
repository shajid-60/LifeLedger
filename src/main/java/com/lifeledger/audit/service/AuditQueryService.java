package com.lifeledger.audit.service;

import com.lifeledger.audit.domain.AuditEvent;
import com.lifeledger.audit.dto.AuditEventResponse;
import com.lifeledger.audit.repository.AuditEventRepository;
import com.lifeledger.audit.repository.AuditEventRepository.Filters;
import com.lifeledger.user.domain.User;
import com.lifeledger.user.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Reads the audit trail for admins; access is enforced by the /admin URL rule. */
@Service
@Transactional(readOnly = true)
public class AuditQueryService {

    private final AuditEventRepository repository;
    private final UserService users;

    public AuditQueryService(AuditEventRepository repository, UserService users) {
        this.repository = repository;
        this.users = users;
    }

    /**
     * @param from inclusive
     * @param to   exclusive
     */
    public Page<AuditEventResponse> search(Long actorId, String entityType, Long entityId, String action,
                                           Instant from, Instant to, Pageable pageable) {
        Specification<AuditEvent> spec = (root, q, cb) -> cb.conjunction();
        for (Specification<AuditEvent> filter : Arrays.asList(Filters.actor(actorId), Filters.entityType(entityType),
                Filters.entityId(entityId), Filters.action(action), Filters.from(from), Filters.to(to))) {
            if (filter != null) {
                spec = spec.and(filter);
            }
        }
        Page<AuditEvent> page = repository.findAll(spec, pageable);
        Map<Long, String> emails = users.findAllById(page.stream().map(AuditEvent::getActorId)
                        .filter(Objects::nonNull).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(User::getId, User::getEmail, (a, b) -> a));
        return page.map(event -> AuditEventResponse.of(event, emails.get(event.getActorId())));
    }
}
