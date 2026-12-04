package com.lifeledger.admin.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.common.exception.BusinessRuleException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.user.UserFixtures;
import com.lifeledger.user.domain.RoleName;
import com.lifeledger.user.domain.User;
import com.lifeledger.auth.dto.ProfileResponse;
import com.lifeledger.user.repository.RoleRepository;
import com.lifeledger.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.lifeledger.user.UserFixtures.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Admin account management without a database: enabling and disabling accounts, replacing roles, the
 * guards that stop an admin locking themselves out, and the audit event for every change.
 */
@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    private static final long ADMIN_ID = 1L;

    @Mock private UserRepository users;
    @Mock private RoleRepository roles;
    @Mock private CurrentUserProvider currentUser;
    @Mock private ApplicationEventPublisher events;
    @InjectMocks private AdminUserService service;

    @BeforeEach
    void setUp() {
        lenient().when(currentUser.currentUserId()).thenReturn(ADMIN_ID);
        lenient().when(roles.findByNameIn(anyCollection())).thenAnswer(inv -> {
            Collection<RoleName> names = inv.getArgument(0);
            return names.stream().map(UserFixtures::role).toList();
        });
    }

    private User existing(long id, RoleName first, RoleName... more) {
        User user = user(id, "user" + id + "@example.com", "hash", first, more);
        when(users.findById(id)).thenReturn(Optional.of(user));
        return user;
    }

    private AuditableEvent publishedEvent() {
        ArgumentCaptor<AuditableEvent> event = ArgumentCaptor.forClass(AuditableEvent.class);
        verify(events).publishEvent(event.capture());
        return event.getValue();
    }

    @SuppressWarnings("unchecked")
    private Collection<RoleName> requestedFromDatabase() {
        ArgumentCaptor<Collection<RoleName>> names = ArgumentCaptor.forClass(Collection.class);
        verify(roles).findByNameIn(names.capture());
        return names.getValue();
    }

    // ---------- list ----------

    @Test
    @SuppressWarnings("unchecked")
    void list_returnsProfilesWithSortedRoleNames() {
        Pageable pageable = PageRequest.of(0, 20);
        User user = user(7L, "bina@example.com", "hash", RoleName.SELLER, RoleName.BUYER);
        when(users.findAll(any(Specification.class), eq(pageable))).thenReturn(new PageImpl<>(List.of(user), pageable, 1));

        List<ProfileResponse> content = service.list("bina", RoleName.BUYER, true, pageable).getContent();

        assertThat(content).singleElement().satisfies(p -> {
            assertThat(p.email()).isEqualTo("bina@example.com");
            assertThat(p.roles()).containsExactly("BUYER", "SELLER");
            assertThat(p.enabled()).isTrue();
        });
    }

    // ---------- enable / disable ----------

    @Test
    void setEnabled_false_disablesTheAccount_andAudits() {
        existing(7L, RoleName.BUYER);

        ProfileResponse response = service.setEnabled(7L, false);

        assertThat(response.enabled()).isFalse();
        AuditableEvent event = publishedEvent();
        assertThat(event.action()).isEqualTo("USER_DISABLED");
        assertThat(event.actorId()).isEqualTo(ADMIN_ID);
        assertThat(event.details()).containsEntry("email", "user7@example.com");
    }

    @Test
    void setEnabled_true_enablesTheAccountAgain() {
        User user = existing(7L, RoleName.BUYER);
        user.setEnabled(false);

        assertThat(service.setEnabled(7L, true).enabled()).isTrue();
        assertThat(publishedEvent().action()).isEqualTo("USER_ENABLED");
    }

    @Test
    void setEnabled_false_onYourOwnAccount_isRejected_beforeLoadingAnything() {
        assertThatThrownBy(() -> service.setEnabled(ADMIN_ID, false))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("own account");
        verify(users, never()).findById(anyLong());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void setEnabled_unknownUser_isNotFound() {
        when(users.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.setEnabled(99L, false)).isInstanceOf(NotFoundException.class);
    }

    // ---------- roles ----------

    @Test
    void replaceRoles_setsExactlyTheRequestedRoles_andAuditsBeforeAndAfter() {
        User user = existing(7L, RoleName.BUYER);

        ProfileResponse response = service.replaceRoles(7L, Set.of(RoleName.SELLER, RoleName.BUYER));

        assertThat(response.roles()).containsExactly("BUYER", "SELLER");
        assertThat(user.roleNames()).containsExactlyInAnyOrder("BUYER", "SELLER");
        AuditableEvent event = publishedEvent();
        assertThat(event.action()).isEqualTo("USER_ROLES_CHANGED");
        assertThat(event.details()).containsEntry("before", "[BUYER]").containsEntry("after", "[BUYER, SELLER]");
    }

    @Test
    void replaceRoles_cannotGrantRepairShop_thatComesFromApprovingAShop() {
        existing(7L, RoleName.SELLER);

        assertThatThrownBy(() -> service.replaceRoles(7L, Set.of(RoleName.SELLER, RoleName.REPAIR_SHOP)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("REPAIR_SHOP");
        verify(roles, never()).findByNameIn(anyCollection());
    }

    @Test
    void replaceRoles_keepsRepairShop_whenTheAdminLeavesItOut() {
        User shopManager = existing(4L, RoleName.SELLER, RoleName.REPAIR_SHOP);

        service.replaceRoles(4L, Set.of(RoleName.BUYER));

        assertThat(requestedFromDatabase()).containsExactlyInAnyOrder(RoleName.BUYER, RoleName.REPAIR_SHOP);
        assertThat(shopManager.roleNames()).containsExactlyInAnyOrder("BUYER", "REPAIR_SHOP");
    }

    @Test
    void replaceRoles_removingYourOwnAdminRole_isRejected() {
        User me = existing(ADMIN_ID, RoleName.ADMIN);

        assertThatThrownBy(() -> service.replaceRoles(ADMIN_ID, Set.of(RoleName.SELLER)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("own ADMIN");
        assertThat(me.roleNames()).containsExactly("ADMIN");
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void replaceRoles_onYourself_keepingAdmin_isAllowed() {
        existing(ADMIN_ID, RoleName.ADMIN);

        assertThat(service.replaceRoles(ADMIN_ID, Set.of(RoleName.ADMIN, RoleName.BUYER)).roles())
                .containsExactly("ADMIN", "BUYER");
    }

    @Test
    void replaceRoles_unknownUser_isNotFound() {
        when(users.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.replaceRoles(99L, Set.of(RoleName.BUYER))).isInstanceOf(NotFoundException.class);
    }
}
