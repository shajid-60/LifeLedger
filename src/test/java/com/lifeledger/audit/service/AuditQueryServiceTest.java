package com.lifeledger.audit.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.audit.domain.AuditEvent;
import com.lifeledger.audit.dto.AuditEventResponse;
import com.lifeledger.audit.repository.AuditEventRepository;
import com.lifeledger.user.domain.RoleName;
import com.lifeledger.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static com.lifeledger.user.UserFixtures.user;
import static com.lifeledger.user.UserFixtures.withId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Reading the audit log: events come back page by page with the actor's email looked up once per page;
 * system events (no actor) stay without one.
 */
@ExtendWith(MockitoExtension.class)
class AuditQueryServiceTest {

    private static final Pageable PAGE = PageRequest.of(0, 25);

    @Mock private AuditEventRepository repository;
    @Mock private UserService users;
    @InjectMocks private AuditQueryService service;

    private static AuditEvent event(long id, Long actorId, String action) {
        return withId(AuditEvent.from(new AuditableEvent(actorId, action, "Product", 5L,
                Map.of("publicCode", "LL7K2M9QXH4R"), Instant.parse("2026-12-04T10:00:00Z"))), id);
    }

    @SuppressWarnings("unchecked")
    private void repositoryReturns(List<AuditEvent> events) {
        when(repository.findAll(any(Specification.class), eq(PAGE))).thenReturn(new PageImpl<>(events, PAGE, events.size()));
    }

    @Test
    void search_addsEachActorsEmail_lookingUsersUpOncePerPage() {
        repositoryReturns(List.of(event(1, 3L, "PRODUCT_REGISTERED"), event(2, 3L, "PRODUCT_UPDATED"),
                event(3, 1L, "USER_DISABLED")));
        when(users.findAllById(anyCollection())).thenReturn(List.of(
                user(3L, "seller@example.com", "hash", RoleName.SELLER),
                user(1L, "admin@example.com", "hash", RoleName.ADMIN)));

        Page<AuditEventResponse> page = service.search(null, null, null, null, null, null, PAGE);

        assertThat(page.getContent()).extracting(AuditEventResponse::actorEmail)
                .containsExactly("seller@example.com", "seller@example.com", "admin@example.com");
        assertThat(page.getContent().get(0).details()).containsEntry("publicCode", "LL7K2M9QXH4R");
        assertThat(page.getContent().get(0).occurredAt()).isEqualTo(Instant.parse("2026-12-04T10:00:00Z"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<Long>> ids = ArgumentCaptor.forClass(Collection.class);
        verify(users).findAllById(ids.capture());
        assertThat(ids.getValue()).containsExactlyInAnyOrder(3L, 1L);
    }

    @Test
    void search_systemEventWithoutActor_hasNoEmail_andIsNotLookedUp() {
        repositoryReturns(List.of(event(1, null, "ADMIN_BOOTSTRAPPED")));
        when(users.findAllById(anyCollection())).thenReturn(List.of());

        AuditEventResponse response = service.search(null, null, null, null, null, null, PAGE).getContent().get(0);

        assertThat(response.actorId()).isNull();
        assertThat(response.actorEmail()).isNull();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<Long>> ids = ArgumentCaptor.forClass(Collection.class);
        verify(users).findAllById(ids.capture());
        assertThat(ids.getValue()).isEmpty();
    }

    @Test
    void search_actorWhoseAccountIsGone_keepsTheIdWithoutEmail() {
        repositoryReturns(List.of(event(1, 42L, "PRODUCT_DELETED")));
        when(users.findAllById(anyCollection())).thenReturn(List.of());

        AuditEventResponse response = service.search(42L, "Product", 5L, "PRODUCT_DELETED",
                Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2026-12-05T00:00:00Z"), PAGE).getContent().get(0);

        assertThat(response.actorId()).isEqualTo(42L);
        assertThat(response.actorEmail()).isNull();
        assertThat(response.action()).isEqualTo("PRODUCT_DELETED");
    }

    @Test
    void search_noMatches_returnsAnEmptyPage() {
        repositoryReturns(List.of());
        when(users.findAllById(anyCollection())).thenReturn(List.of());

        Page<AuditEventResponse> page = service.search(null, "Warranty", null, null, null, null, PAGE);

        assertThat(page.getTotalElements()).isZero();
        assertThat(page.getContent()).isEmpty();
    }
}
