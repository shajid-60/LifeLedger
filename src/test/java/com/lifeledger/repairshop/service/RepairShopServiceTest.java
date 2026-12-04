package com.lifeledger.repairshop.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.common.exception.ConflictException;
import com.lifeledger.common.exception.ForbiddenException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.repairshop.domain.RepairShop;
import com.lifeledger.repairshop.domain.RepairShopStatus;
import com.lifeledger.repairshop.dto.RepairShopRequest;
import com.lifeledger.repairshop.dto.RepairShopResponse;
import com.lifeledger.repairshop.dto.RepairShopUpdateRequest;
import com.lifeledger.repairshop.repository.RepairShopRepository;
import com.lifeledger.user.domain.RoleName;
import com.lifeledger.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static com.lifeledger.user.UserFixtures.principal;
import static com.lifeledger.user.UserFixtures.withId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link RepairShopService}: the repair-shop life cycle (apply, approve, reject,
 * suspend), who may do each step, and the REPAIR_SHOP role that follows approval.
 */
@ExtendWith(MockitoExtension.class)
class RepairShopServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
    private static final Long MANAGER_ID = 11L;
    private static final Long ADMIN_ID = 1L;
    private static final Long SHOP_ID = 5L;

    @Mock private RepairShopRepository shops;
    @Mock private UserService users;
    @Mock private CurrentUserProvider currentUser;
    @Mock private ApplicationEventPublisher events;

    private RepairShopService service;

    @BeforeEach
    void setUp() {
        service = new RepairShopService(shops, users, currentUser, events, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    // ---- apply ------------------------------------------------------------------------------

    @Test
    void apply_asBuyer_createsPendingShop_withUpperCaseLicence() {
        when(currentUser.currentUser()).thenReturn(principal(MANAGER_ID, RoleName.BUYER));
        when(shops.findByManagerId(MANAGER_ID)).thenReturn(Optional.empty());
        when(shops.existsByLicenceNoIgnoreCase("LIC-KHL-9")).thenReturn(false);
        when(shops.saveAndFlush(any(RepairShop.class))).thenAnswer(inv -> withId(inv.getArgument(0), SHOP_ID));

        RepairShopResponse response = service.apply(new RepairShopRequest(" FixIt ", " Khulna ", " lic-khl-9 "));

        assertThat(response.id()).isEqualTo(SHOP_ID);
        assertThat(response.status()).isEqualTo(RepairShopStatus.PENDING);
        assertThat(response.licenceNo()).isEqualTo("LIC-KHL-9");
        assertThat(response.name()).isEqualTo("FixIt");
        assertThat(response.managerId()).isEqualTo(MANAGER_ID);
        assertThat(publishedEvent().action()).isEqualTo("REPAIR_SHOP_APPLIED");
        verify(users, never()).grantRole(anyLong(), any());
    }

    @Test
    void apply_withoutSellerOrBuyerRole_isForbidden() {
        when(currentUser.currentUser()).thenReturn(principal(MANAGER_ID, RoleName.ADMIN));

        assertThatThrownBy(() -> service.apply(new RepairShopRequest("X", "Y", "LIC-1")))
                .isInstanceOf(ForbiddenException.class);
        verify(shops, never()).saveAndFlush(any());
    }

    @Test
    void apply_licenceAlreadyRegistered_isConflict() {
        when(currentUser.currentUser()).thenReturn(principal(MANAGER_ID, RoleName.SELLER));
        when(shops.findByManagerId(MANAGER_ID)).thenReturn(Optional.empty());
        when(shops.existsByLicenceNoIgnoreCase("LIC-1")).thenReturn(true);

        assertThatThrownBy(() -> service.apply(new RepairShopRequest("X", "Y", "lic-1")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("LIC-1");
    }

    @Test
    void apply_whileOwnShopIsPending_isConflict() {
        when(currentUser.currentUser()).thenReturn(principal(MANAGER_ID, RoleName.BUYER));
        when(shops.findByManagerId(MANAGER_ID)).thenReturn(Optional.of(shop(RepairShopStatus.PENDING)));
        when(shops.existsByLicenceNoIgnoreCaseAndIdNot("LIC-2", SHOP_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.apply(new RepairShopRequest("X", "Y", "LIC-2")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("PENDING");
    }

    @Test
    void apply_afterRejection_reusesTheSameShop_backToPending() {
        RepairShop rejected = shop(RepairShopStatus.REJECTED);
        when(currentUser.currentUser()).thenReturn(principal(MANAGER_ID, RoleName.BUYER));
        when(shops.findByManagerId(MANAGER_ID)).thenReturn(Optional.of(rejected));
        when(shops.existsByLicenceNoIgnoreCaseAndIdNot("LIC-NEW", SHOP_ID)).thenReturn(false);

        RepairShopResponse response = service.apply(new RepairShopRequest("Better Shop", "Dhaka", "lic-new"));

        assertThat(response.id()).isEqualTo(SHOP_ID);
        assertThat(rejected.getStatus()).isEqualTo(RepairShopStatus.PENDING);
        assertThat(rejected.getLicenceNo()).isEqualTo("LIC-NEW");
        verify(shops, never()).saveAndFlush(any());
    }

    // ---- approve / reject / suspend ---------------------------------------------------------

    @Test
    void approve_byAdmin_setsApprover_andGrantsRepairShopRole() {
        RepairShop pending = shop(RepairShopStatus.PENDING);
        when(currentUser.currentUser()).thenReturn(principal(ADMIN_ID, RoleName.ADMIN));
        when(shops.findById(SHOP_ID)).thenReturn(Optional.of(pending));

        RepairShopResponse response = service.approve(SHOP_ID);

        assertThat(response.status()).isEqualTo(RepairShopStatus.APPROVED);
        assertThat(response.approvedBy()).isEqualTo(ADMIN_ID);
        assertThat(response.approvedAt()).isEqualTo(NOW);
        verify(users).grantRole(MANAGER_ID, RoleName.REPAIR_SHOP);
        AuditableEvent event = publishedEvent();
        assertThat(event.action()).isEqualTo("REPAIR_SHOP_APPROVED");
        assertThat(event.actorId()).isEqualTo(ADMIN_ID);
        assertThat(event.details()).containsEntry("managerId", MANAGER_ID);
    }

    @Test
    void approve_byNonAdmin_isForbidden_andChangesNothing() {
        when(currentUser.currentUser()).thenReturn(principal(MANAGER_ID, RoleName.SELLER));

        assertThatThrownBy(() -> service.approve(SHOP_ID)).isInstanceOf(ForbiddenException.class);
        verify(shops, never()).findById(anyLong());
        verify(users, never()).grantRole(anyLong(), any());
    }

    @Test
    void approve_alreadyApproved_isConflict_andGrantsNoRole() {
        RepairShop approved = shop(RepairShopStatus.PENDING);
        approved.approve(ADMIN_ID, NOW.minusSeconds(3600));
        when(currentUser.currentUser()).thenReturn(principal(ADMIN_ID, RoleName.ADMIN));
        when(shops.findById(SHOP_ID)).thenReturn(Optional.of(approved));

        assertThatThrownBy(() -> service.approve(SHOP_ID)).isInstanceOf(ConflictException.class);
        verify(users, never()).grantRole(anyLong(), any());
    }

    @Test
    void approve_unknownShop_isNotFound() {
        when(currentUser.currentUser()).thenReturn(principal(ADMIN_ID, RoleName.ADMIN));
        when(shops.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.approve(99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void reject_withReason_recordsTheReasonInTheAuditEvent() {
        when(currentUser.currentUser()).thenReturn(principal(ADMIN_ID, RoleName.ADMIN));
        when(shops.findById(SHOP_ID)).thenReturn(Optional.of(shop(RepairShopStatus.PENDING)));

        RepairShopResponse response = service.reject(SHOP_ID, "  Licence expired ");

        assertThat(response.status()).isEqualTo(RepairShopStatus.REJECTED);
        assertThat(publishedEvent().details()).containsEntry("reason", "Licence expired");
        verify(users, never()).grantRole(anyLong(), any());
    }

    @Test
    void suspend_approvedShop_removesRepairShopRole() {
        RepairShop approved = shop(RepairShopStatus.PENDING);
        approved.approve(ADMIN_ID, NOW.minusSeconds(3600));
        when(currentUser.currentUser()).thenReturn(principal(ADMIN_ID, RoleName.ADMIN));
        when(shops.findById(SHOP_ID)).thenReturn(Optional.of(approved));

        service.suspend(SHOP_ID);

        assertThat(approved.getStatus()).isEqualTo(RepairShopStatus.SUSPENDED);
        verify(users).revokeRole(MANAGER_ID, RoleName.REPAIR_SHOP);
        assertThat(publishedEvent().action()).isEqualTo("REPAIR_SHOP_SUSPENDED");
    }

    @Test
    void suspend_pendingShop_isConflict_andKeepsRoles() {
        when(currentUser.currentUser()).thenReturn(principal(ADMIN_ID, RoleName.ADMIN));
        when(shops.findById(SHOP_ID)).thenReturn(Optional.of(shop(RepairShopStatus.PENDING)));

        assertThatThrownBy(() -> service.suspend(SHOP_ID)).isInstanceOf(ConflictException.class);
        verify(users, never()).revokeRole(anyLong(), any());
    }

    // ---- update -----------------------------------------------------------------------------

    @Test
    void update_byManager_changesNameAndAddress() {
        RepairShop pending = shop(RepairShopStatus.PENDING);
        when(shops.findById(SHOP_ID)).thenReturn(Optional.of(pending));
        when(currentUser.currentUserId()).thenReturn(MANAGER_ID);

        RepairShopResponse response = service.update(SHOP_ID, new RepairShopUpdateRequest(" New Name ", " Jessore "));

        assertThat(response.name()).isEqualTo("New Name");
        assertThat(response.address()).isEqualTo("Jessore");
    }

    @Test
    void update_bySomeoneElse_isForbidden() {
        when(shops.findById(SHOP_ID)).thenReturn(Optional.of(shop(RepairShopStatus.PENDING)));
        when(currentUser.currentUserId()).thenReturn(99L);

        assertThatThrownBy(() -> service.update(SHOP_ID, new RepairShopUpdateRequest("X", "Y")))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void update_rejectedShop_isConflict() {
        RepairShop rejected = shop(RepairShopStatus.REJECTED);
        when(shops.findById(SHOP_ID)).thenReturn(Optional.of(rejected));
        when(currentUser.currentUserId()).thenReturn(MANAGER_ID);

        assertThatThrownBy(() -> service.update(SHOP_ID, new RepairShopUpdateRequest("X", "Y")))
                .isInstanceOf(ConflictException.class);
    }

    // ---- public directory and the M1 -> M3 contract ----------------------------------------

    @Test
    void listApproved_escapesLikeWildcardsInSearch() {
        Pageable page = PageRequest.of(0, 20);
        // "%" and "_" typed by a user are literal characters, not SQL wildcards
        String expectedPattern = "%50\\%\\_off%";
        when(shops.searchApproved(expectedPattern, page)).thenReturn(Page.empty());

        service.listApproved(" 50%_OFF ", page);

        verify(shops).searchApproved(expectedPattern, page);
    }

    @Test
    void listApproved_withoutSearch_listsApprovedShops() {
        Pageable page = PageRequest.of(0, 20);
        RepairShop approved = shop(RepairShopStatus.PENDING);
        approved.approve(ADMIN_ID, NOW);
        when(shops.findByStatus(RepairShopStatus.APPROVED, page))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(approved)));

        assertThat(service.listApproved(null, page).getContent())
                .singleElement()
                .satisfies(s -> assertThat(s.name()).isEqualTo("FixIt"));
    }

    @Test
    void queryContract_answersFromApprovedShopsOnly() {
        RepairShop approved = shop(RepairShopStatus.PENDING);
        approved.approve(ADMIN_ID, NOW);
        when(shops.findByManagerIdAndStatus(MANAGER_ID, RepairShopStatus.APPROVED)).thenReturn(Optional.of(approved));
        when(shops.existsByIdAndStatus(SHOP_ID, RepairShopStatus.APPROVED)).thenReturn(true);

        assertThat(service.findApprovedShopIdByManager(MANAGER_ID)).contains(SHOP_ID);
        assertThat(service.isApproved(SHOP_ID)).isTrue();
    }

    // ---------------------------------------------------------------------------------------

    /** A saved shop managed by MANAGER_ID, moved to the given status the legal way. */
    private static RepairShop shop(RepairShopStatus status) {
        RepairShop shop = withId(new RepairShop(MANAGER_ID, "FixIt", "Khulna", "LIC-KHL-1"), SHOP_ID);
        if (status == RepairShopStatus.REJECTED) {
            shop.reject();
        }
        return shop;
    }

    private AuditableEvent publishedEvent() {
        ArgumentCaptor<AuditableEvent> event = ArgumentCaptor.forClass(AuditableEvent.class);
        verify(events).publishEvent(event.capture());
        return event.getValue();
    }
}
