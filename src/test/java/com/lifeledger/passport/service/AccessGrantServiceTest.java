package com.lifeledger.passport.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.common.exception.BusinessRuleException;
import com.lifeledger.common.exception.ConflictException;
import com.lifeledger.common.exception.ForbiddenException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.lookup.UserDirectory;
import com.lifeledger.lookup.UserInfo;
import com.lifeledger.passport.domain.GrantStatus;
import com.lifeledger.passport.domain.ProductAccessGrant;
import com.lifeledger.passport.dto.AccessGrantRequest;
import com.lifeledger.passport.dto.AccessGrantResponse;
import com.lifeledger.passport.repository.ProductAccessGrantRepository;
import com.lifeledger.product.domain.Product;
import com.lifeledger.product.domain.ProductCategory;
import com.lifeledger.product.service.ProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Access-grant rules without a database: expiry limits, who may receive a grant, no duplicates,
 * revoking, and who may see a product's full history. The clock is fixed so expiry is exact.
 */
@ExtendWith(MockitoExtension.class)
class AccessGrantServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
    private static final long OWNER_ID = 3L;
    private static final long PRODUCT_ID = 5L;
    private static final UserInfo BUYER = new UserInfo(7L, "Bina Buyer", "bina@example.com", true);

    @Mock private ProductAccessGrantRepository grants;
    @Mock private ProductService products;
    @Mock private UserDirectory users;
    @Mock private CurrentUserProvider currentUser;
    @Mock private ApplicationEventPublisher events;

    private AccessGrantService service;
    private Product product;

    @BeforeEach
    void setUp() {
        service = new AccessGrantService(grants, products, users, currentUser, events,
                Clock.fixed(NOW, ZoneOffset.UTC));
        product = new Product("LL7K2M9QXH4R", mock(ProductCategory.class), OWNER_ID, "CN0XPS13-1001", "Dell",
                "XPS 13", LocalDate.of(2025, 3, 10));
        ReflectionTestUtils.setField(product, "id", PRODUCT_ID);
        lenient().when(products.requireOwned(PRODUCT_ID)).thenReturn(product);
        lenient().when(currentUser.currentUserId()).thenReturn(OWNER_ID);
    }

    private void buyerExists() {
        when(users.findByEmail(BUYER.email())).thenReturn(Optional.of(BUYER));
        when(users.hasRole(BUYER.id(), "BUYER")).thenReturn(true);
    }

    private void savesWithId(long id) {
        when(grants.saveAndFlush(any(ProductAccessGrant.class))).thenAnswer(inv -> {
            ProductAccessGrant saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", id);
            return saved;
        });
    }

    private static ProductAccessGrant grant(long id, long granteeId, Instant expiresAt) {
        ProductAccessGrant grant = new ProductAccessGrant(PRODUCT_ID, granteeId, expiresAt);
        ReflectionTestUtils.setField(grant, "id", id);
        return grant;
    }

    // ---------- grant ----------

    @Test
    void grant_withoutExpiry_lasts30Days_andIsAudited() {
        buyerExists();
        savesWithId(11L);

        AccessGrantResponse response = service.grant(PRODUCT_ID, new AccessGrantRequest(BUYER.email(), null));

        assertThat(response.expiresAt()).isEqualTo(NOW.plus(Duration.ofDays(30)));
        assertThat(response.status()).isEqualTo(GrantStatus.ACTIVE);
        assertThat(response.grantee().email()).isEqualTo(BUYER.email());

        ArgumentCaptor<AuditableEvent> event = ArgumentCaptor.forClass(AuditableEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().action()).isEqualTo("ACCESS_GRANTED");
        assertThat(event.getValue().entityId()).isEqualTo(11L);
        assertThat(event.getValue().details()).containsEntry("granteeId", BUYER.id());
    }

    @Test
    void grant_exactlyOneYear_isAllowed() {
        buyerExists();
        savesWithId(12L);
        Instant oneYear = NOW.plus(AccessGrantService.MAX_DURATION);

        assertThat(service.grant(PRODUCT_ID, new AccessGrantRequest(BUYER.email(), oneYear)).expiresAt())
                .isEqualTo(oneYear);
    }

    @Test
    void grant_expiringNowOrInThePast_isRejected() {
        assertThatThrownBy(() -> service.grant(PRODUCT_ID, new AccessGrantRequest(BUYER.email(), NOW)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("future");
        assertThatThrownBy(() -> service.grant(PRODUCT_ID,
                new AccessGrantRequest(BUYER.email(), NOW.minusSeconds(60))))
                .isInstanceOf(BusinessRuleException.class);
        verify(grants, never()).saveAndFlush(any());
    }

    @Test
    void grant_longerThanOneYear_isRejected() {
        Instant tooLate = NOW.plus(AccessGrantService.MAX_DURATION).plusSeconds(1);

        assertThatThrownBy(() -> service.grant(PRODUCT_ID, new AccessGrantRequest(BUYER.email(), tooLate)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("365 days");
    }

    @Test
    void grant_toUnknownEmail_isNotFound() {
        when(users.findByEmail(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.grant(PRODUCT_ID, new AccessGrantRequest("nobody@example.com", null)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void grant_toYourself_isRejected() {
        UserInfo owner = new UserInfo(OWNER_ID, "Sami Seller", "sami@example.com", true);
        when(users.findByEmail(owner.email())).thenReturn(Optional.of(owner));

        assertThatThrownBy(() -> service.grant(PRODUCT_ID, new AccessGrantRequest(owner.email(), null)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("already own");
    }

    @Test
    void grant_toAccountWithoutBuyerRole_isRejected() {
        when(users.findByEmail(BUYER.email())).thenReturn(Optional.of(BUYER));
        when(users.hasRole(BUYER.id(), "BUYER")).thenReturn(false);

        assertThatThrownBy(() -> service.grant(PRODUCT_ID, new AccessGrantRequest(BUYER.email(), null)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("BUYER");
    }

    @Test
    void grant_toDisabledAccount_isRejected() {
        UserInfo disabled = new UserInfo(8L, "Old Buyer", "old@example.com", false);
        when(users.findByEmail(disabled.email())).thenReturn(Optional.of(disabled));

        assertThatThrownBy(() -> service.grant(PRODUCT_ID, new AccessGrantRequest(disabled.email(), null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void grant_whileAnotherGrantIsActive_isAConflict() {
        buyerExists();
        when(grants.existsByProductIdAndGranteeIdAndRevokedAtIsNullAndExpiresAtAfter(PRODUCT_ID, BUYER.id(), NOW))
                .thenReturn(true);

        assertThatThrownBy(() -> service.grant(PRODUCT_ID, new AccessGrantRequest(BUYER.email(), null)))
                .isInstanceOf(ConflictException.class);
        verify(grants, never()).saveAndFlush(any());
    }

    @Test
    void grant_byNonOwner_isForbiddenBeforeAnythingElse() {
        when(products.requireOwned(PRODUCT_ID)).thenThrow(new ForbiddenException("Only the owner"));

        assertThatThrownBy(() -> service.grant(PRODUCT_ID, new AccessGrantRequest(BUYER.email(), null)))
                .isInstanceOf(ForbiddenException.class);
        verify(users, never()).findByEmail(anyString());
    }

    // ---------- list ----------

    @Test
    void list_showsEachGrantWithItsStatusAtThisMoment() {
        ProductAccessGrant active = grant(1L, BUYER.id(), NOW.plus(Duration.ofDays(5)));
        ProductAccessGrant expired = grant(2L, BUYER.id(), NOW.minus(Duration.ofDays(1)));
        ProductAccessGrant revoked = grant(3L, BUYER.id(), NOW.plus(Duration.ofDays(5)));
        revoked.revoke(NOW.minus(Duration.ofHours(1)));
        when(grants.findByProductIdOrderByCreatedAtDescIdDesc(PRODUCT_ID)).thenReturn(List.of(active, expired, revoked));
        when(users.findAllById(any())).thenReturn(Map.of(BUYER.id(), BUYER));

        List<AccessGrantResponse> list = service.list(PRODUCT_ID);

        assertThat(list).extracting(AccessGrantResponse::status)
                .containsExactly(GrantStatus.ACTIVE, GrantStatus.EXPIRED, GrantStatus.REVOKED);
        assertThat(list.get(0).grantee().name()).isEqualTo(BUYER.name());
    }

    // ---------- revoke ----------

    @Test
    void revoke_setsRevokedAtToNow_andIsAudited() {
        ProductAccessGrant grant = grant(11L, BUYER.id(), NOW.plus(Duration.ofDays(5)));
        when(grants.findByIdAndProductId(11L, PRODUCT_ID)).thenReturn(Optional.of(grant));

        service.revoke(PRODUCT_ID, 11L);

        assertThat(grant.getRevokedAt()).isEqualTo(NOW);
        ArgumentCaptor<AuditableEvent> event = ArgumentCaptor.forClass(AuditableEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().action()).isEqualTo("ACCESS_REVOKED");
    }

    @Test
    void revoke_unknownGrant_isNotFound() {
        when(grants.findByIdAndProductId(99L, PRODUCT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.revoke(PRODUCT_ID, 99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void revoke_twice_isAConflict() {
        ProductAccessGrant grant = grant(11L, BUYER.id(), NOW.plus(Duration.ofDays(5)));
        grant.revoke(NOW.minus(Duration.ofHours(1)));
        when(grants.findByIdAndProductId(11L, PRODUCT_ID)).thenReturn(Optional.of(grant));

        assertThatThrownBy(() -> service.revoke(PRODUCT_ID, 11L)).isInstanceOf(ConflictException.class);
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void revokeAll_revokesEveryOpenGrant_andReturnsTheCount() {
        ProductAccessGrant first = grant(1L, 7L, NOW.plus(Duration.ofDays(5)));
        ProductAccessGrant second = grant(2L, 8L, NOW.minus(Duration.ofDays(1)));
        when(grants.findByProductIdAndRevokedAtIsNull(PRODUCT_ID)).thenReturn(List.of(first, second));

        assertThat(service.revokeAll(PRODUCT_ID)).isEqualTo(2);
        assertThat(first.getRevokedAt()).isEqualTo(NOW);
        assertThat(second.getRevokedAt()).isEqualTo(NOW);
    }

    // ---------- who can see the full history ----------

    @Test
    void canViewHistory_ownerYes_activeGranteeYes_strangerNo() {
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product));
        when(grants.existsByProductIdAndGranteeIdAndRevokedAtIsNullAndExpiresAtAfter(PRODUCT_ID, BUYER.id(), NOW))
                .thenReturn(true);

        assertThat(service.canViewHistory(PRODUCT_ID, OWNER_ID)).isTrue();
        assertThat(service.canViewHistory(PRODUCT_ID, BUYER.id())).isTrue();
        assertThat(service.canViewHistory(PRODUCT_ID, 42L)).isFalse();
    }

    @Test
    void canViewHistory_unknownProduct_isFalse() {
        when(products.findById(anyLong())).thenReturn(Optional.empty());

        assertThat(service.canViewHistory(999L, OWNER_ID)).isFalse();
    }
}
