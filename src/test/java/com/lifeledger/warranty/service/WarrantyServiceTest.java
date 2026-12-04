package com.lifeledger.warranty.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.common.exception.ConflictException;
import com.lifeledger.common.exception.ForbiddenException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.AuthenticatedUser;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.passport.service.AccessGrantService;
import com.lifeledger.product.domain.Product;
import com.lifeledger.product.domain.ProductCategory;
import com.lifeledger.product.service.ProductService;
import com.lifeledger.warranty.domain.Warranty;
import com.lifeledger.warranty.dto.WarrantyRequest;
import com.lifeledger.warranty.dto.WarrantyResponse;
import com.lifeledger.warranty.repository.WarrantyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Warranty rules without a database: only the owner changes warranties, never on an archived product;
 * owner, admin and active grantees may read them; every change is audited. Today is fixed at 4 Dec 2026.
 */
@ExtendWith(MockitoExtension.class)
class WarrantyServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 4);
    private static final long OWNER_ID = 3L;
    private static final long PRODUCT_ID = 5L;

    @Mock private WarrantyRepository warranties;
    @Mock private ProductService products;
    @Mock private AccessGrantService grants;
    @Mock private CurrentUserProvider currentUser;
    @Mock private ApplicationEventPublisher events;

    private WarrantyService service;
    private Product product;

    @BeforeEach
    void setUp() {
        service = new WarrantyService(warranties, products, grants, currentUser, events, Clock.fixed(NOW, ZoneOffset.UTC));
        product = new Product("LL7K2M9QXH4R", mock(ProductCategory.class), OWNER_ID, "CN0XPS13-1001", "Dell",
                "XPS 13", LocalDate.of(2025, 3, 10));
        ReflectionTestUtils.setField(product, "id", PRODUCT_ID);
        lenient().when(products.requireOwned(PRODUCT_ID)).thenReturn(product);
        lenient().when(currentUser.currentUserId()).thenReturn(OWNER_ID);
    }

    private void loggedIn(long id, String... roles) {
        when(currentUser.currentUser()).thenReturn(new AuthenticatedUser(id, "user" + id + "@example.com", Set.of(roles)));
    }

    private static Warranty warranty(long id, LocalDate start, LocalDate end) {
        Warranty warranty = new Warranty(PRODUCT_ID, "Dell Care", start, end, null);
        ReflectionTestUtils.setField(warranty, "id", id);
        return warranty;
    }

    private AuditableEvent publishedEvent() {
        ArgumentCaptor<AuditableEvent> event = ArgumentCaptor.forClass(AuditableEvent.class);
        verify(events).publishEvent(event.capture());
        return event.getValue();
    }

    // ---------- create ----------

    @Test
    void create_byOwner_trimsInput_savesAndAudits() {
        when(warranties.saveAndFlush(any(Warranty.class))).thenAnswer(inv -> {
            Warranty saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 21L);
            return saved;
        });

        WarrantyResponse response = service.create(PRODUCT_ID,
                new WarrantyRequest("  Dell Care  ", TODAY.minusMonths(1), TODAY.plusYears(1), "   "));

        assertThat(response.id()).isEqualTo(21L);
        assertThat(response.provider()).isEqualTo("Dell Care");
        assertThat(response.terms()).isNull();
        assertThat(response.active()).isTrue();
        AuditableEvent event = publishedEvent();
        assertThat(event.action()).isEqualTo("WARRANTY_ADDED");
        assertThat(event.details()).containsEntry("productId", PRODUCT_ID).containsEntry("provider", "Dell Care");
    }

    @Test
    void create_onArchivedProduct_isAConflict() {
        product.archive();

        assertThatThrownBy(() -> service.create(PRODUCT_ID,
                new WarrantyRequest("Dell Care", TODAY, TODAY.plusYears(1), null)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("archived");
        verify(warranties, never()).saveAndFlush(any());
    }

    @Test
    void create_byNonOwner_isForbidden() {
        when(products.requireOwned(PRODUCT_ID)).thenThrow(new ForbiddenException("Only the owner"));

        assertThatThrownBy(() -> service.create(PRODUCT_ID,
                new WarrantyRequest("Dell Care", TODAY, TODAY.plusYears(1), null)))
                .isInstanceOf(ForbiddenException.class);
        verify(warranties, never()).saveAndFlush(any());
    }

    // ---------- list ----------

    @Test
    void list_byOwner_showsWhichWarrantiesAreActiveToday() {
        loggedIn(OWNER_ID, "SELLER");
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product));
        when(warranties.findByProductIdOrderByStartDateDescIdDesc(PRODUCT_ID)).thenReturn(List.of(
                warranty(1, TODAY.minusMonths(1), TODAY.plusYears(1)),
                warranty(2, TODAY.minusYears(3), TODAY.minusYears(1))));

        assertThat(service.list(PRODUCT_ID)).extracting(WarrantyResponse::active).containsExactly(true, false);
    }

    @Test
    void list_byAdmin_isAllowed() {
        loggedIn(1L, "ADMIN");
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product));

        assertThat(service.list(PRODUCT_ID)).isEmpty();
    }

    @Test
    void list_byActiveGrantee_isAllowed_byStranger_isForbidden() {
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product));
        when(grants.hasActiveGrant(PRODUCT_ID, 7L)).thenReturn(true);

        loggedIn(7L, "BUYER");
        assertThat(service.list(PRODUCT_ID)).isEmpty();

        loggedIn(42L, "BUYER");
        assertThatThrownBy(() -> service.list(PRODUCT_ID)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void list_unknownProduct_isNotFound() {
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.list(PRODUCT_ID)).isInstanceOf(NotFoundException.class);
    }

    // ---------- update and delete ----------

    @Test
    void update_changesTheWarranty_andAudits() {
        Warranty warranty = warranty(21, TODAY.minusYears(2), TODAY.minusYears(1));
        when(warranties.findByIdAndProductId(21L, PRODUCT_ID)).thenReturn(Optional.of(warranty));

        WarrantyResponse response = service.update(PRODUCT_ID, 21L,
                new WarrantyRequest("Dell ProSupport", TODAY.minusYears(2), TODAY.plusYears(1), " Accidental damage "));

        assertThat(response.provider()).isEqualTo("Dell ProSupport");
        assertThat(response.terms()).isEqualTo("Accidental damage");
        assertThat(response.active()).isTrue();
        assertThat(publishedEvent().action()).isEqualTo("WARRANTY_UPDATED");
    }

    @Test
    void update_warrantyOfAnotherProduct_isNotFound() {
        when(warranties.findByIdAndProductId(99L, PRODUCT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(PRODUCT_ID, 99L,
                new WarrantyRequest("Dell Care", TODAY, TODAY.plusYears(1), null)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void delete_removesTheWarranty_andAudits() {
        Warranty warranty = warranty(21, TODAY.minusMonths(1), TODAY.plusYears(1));
        when(warranties.findByIdAndProductId(21L, PRODUCT_ID)).thenReturn(Optional.of(warranty));

        service.delete(PRODUCT_ID, 21L);

        verify(warranties).delete(warranty);
        assertThat(publishedEvent().action()).isEqualTo("WARRANTY_DELETED");
    }

    @Test
    void delete_onArchivedProduct_isAConflict() {
        product.archive();

        assertThatThrownBy(() -> service.delete(PRODUCT_ID, 21L)).isInstanceOf(ConflictException.class);
        verify(warranties, never()).delete(any(Warranty.class));
    }
}
