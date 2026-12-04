package com.lifeledger.passport.service;

import com.lifeledger.common.exception.ForbiddenException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.AuthenticatedUser;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.lookup.UserDirectory;
import com.lifeledger.lookup.UserInfo;
import com.lifeledger.ownership.service.OwnershipHistoryService;
import com.lifeledger.ownership.service.TimelineService;
import com.lifeledger.passport.dto.FullPassportResponse;
import com.lifeledger.passport.dto.PassportLabel;
import com.lifeledger.passport.dto.PublicPassportResponse;
import com.lifeledger.product.domain.Product;
import com.lifeledger.product.domain.ProductCategory;
import com.lifeledger.product.service.ProductService;
import com.lifeledger.servicerecord.domain.ServiceType;
import com.lifeledger.servicerecord.service.ServiceRecordQueryService;
import com.lifeledger.servicerecord.service.ServiceRecordQueryService.Summary;
import com.lifeledger.servicerecord.service.ServiceRecordService;
import com.lifeledger.warranty.domain.Warranty;
import com.lifeledger.warranty.service.WarrantyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Both passport views without a database: what the public view counts and labels, and who may open
 * the full view. Today is fixed at 4 Dec 2026.
 */
@ExtendWith(MockitoExtension.class)
class PassportServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 4);
    private static final String CODE = "LL7K2M9QXH4R";
    private static final long OWNER_ID = 3L;
    private static final long PRODUCT_ID = 5L;

    @Mock private ProductService products;
    @Mock private WarrantyService warranties;
    @Mock private AccessGrantService grants;
    @Mock private ServiceRecordQueryService serviceSummaries;
    @Mock private ServiceRecordService serviceRecords;
    @Mock private OwnershipHistoryService ownershipHistory;
    @Mock private TimelineService timeline;
    @Mock private UserDirectory users;
    @Mock private CurrentUserProvider currentUser;

    private PassportService service;
    private Product product;

    @BeforeEach
    void setUp() {
        service = new PassportService(products, warranties, grants, serviceSummaries, serviceRecords,
                ownershipHistory, timeline, users, currentUser, Clock.fixed(NOW, ZoneOffset.UTC));
        ProductCategory laptop = mock(ProductCategory.class);
        lenient().when(laptop.getCode()).thenReturn("LAPTOP");
        product = new Product(CODE, laptop, OWNER_ID, "CN0XPS13-1001", "Dell", "XPS 13", LocalDate.of(2025, 3, 10));
        ReflectionTestUtils.setField(product, "id", PRODUCT_ID);
        lenient().when(products.findByPublicCode(CODE)).thenReturn(Optional.of(product));
    }

    private static Summary record(String date, boolean voided) {
        return new Summary(1L, LocalDate.parse(date), ServiceType.REPAIR, "FixIt Khulna", voided, NOW);
    }

    private static Warranty warranty(LocalDate start, LocalDate end) {
        return new Warranty(PRODUCT_ID, "Dell Care", start, end, null);
    }

    private void loggedIn(long id, String... roles) {
        when(currentUser.currentUser()).thenReturn(new AuthenticatedUser(id, "user" + id + "@example.com", Set.of(roles)));
    }

    private void fullViewData() {
        when(serviceRecords.listForProduct(eq(PRODUCT_ID), any())).thenReturn(Page.empty());
        when(users.findById(OWNER_ID)).thenReturn(Optional.of(new UserInfo(OWNER_ID, "Sami Seller", "sami@example.com", true)));
    }

    // ---------- public view ----------

    @Test
    void publicView_countsOnlyNonVoidedRecords_newestFirst_andLabelsThem() {
        when(serviceSummaries.summariesForProduct(PRODUCT_ID)).thenReturn(List.of(
                record("2026-07-01", true), record("2026-06-15", false), record("2026-03-01", false)));
        when(warranties.findByProduct(PRODUCT_ID)).thenReturn(List.of(warranty(TODAY.minusMonths(1), TODAY.plusYears(1))));

        PublicPassportResponse view = service.publicView(CODE);

        assertThat(view.productId()).isEqualTo(PRODUCT_ID);
        assertThat(view.category().code()).isEqualTo("LAPTOP");
        assertThat(view.verifiedServiceCount()).isEqualTo(2);
        assertThat(view.serviceDates()).containsExactly(LocalDate.of(2026, 6, 15), LocalDate.of(2026, 3, 1));
        assertThat(view.lastServiceDate()).isEqualTo(LocalDate.of(2026, 6, 15));
        assertThat(view.underWarranty()).isTrue();
        assertThat(view.labels()).containsExactly(PassportLabel.VERIFIED_SERVICE_HISTORY,
                PassportLabel.HAS_VOIDED_RECORDS, PassportLabel.UNDER_WARRANTY);
    }

    @Test
    void publicView_newProduct_hasNoHistoryAndNoLastServiceDate() {
        PublicPassportResponse view = service.publicView(CODE);

        assertThat(view.verifiedServiceCount()).isZero();
        assertThat(view.lastServiceDate()).isNull();
        assertThat(view.underWarranty()).isFalse();
        assertThat(view.labels()).containsExactly(PassportLabel.NO_SERVICE_HISTORY);
    }

    @Test
    void publicView_onlyVoidedRecords_countsAsNoHistory() {
        when(serviceSummaries.summariesForProduct(PRODUCT_ID)).thenReturn(List.of(record("2026-07-01", true)));

        PublicPassportResponse view = service.publicView(CODE);

        assertThat(view.verifiedServiceCount()).isZero();
        assertThat(view.labels()).containsExactly(PassportLabel.NO_SERVICE_HISTORY, PassportLabel.HAS_VOIDED_RECORDS);
    }

    @Test
    void publicView_unknownCode_isNotFound() {
        when(products.findByPublicCode("LLNOPE000000")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.publicView("LLNOPE000000")).isInstanceOf(NotFoundException.class);
    }

    // ---------- labels ----------

    @Test
    void labels_expiredWarranty_andArchivedProduct() {
        product.archive();

        List<PassportLabel> labels = PassportService.labels(product, List.of(),
                List.of(warranty(TODAY.minusYears(3), TODAY.minusYears(1))), TODAY);

        assertThat(labels).containsExactly(PassportLabel.NO_SERVICE_HISTORY, PassportLabel.WARRANTY_EXPIRED,
                PassportLabel.ARCHIVED);
    }

    @Test
    void labels_warrantyEndingToday_isStillActive() {
        List<PassportLabel> labels = PassportService.labels(product, List.of(),
                List.of(warranty(TODAY.minusYears(1), TODAY)), TODAY);

        assertThat(labels).contains(PassportLabel.UNDER_WARRANTY).doesNotContain(PassportLabel.WARRANTY_EXPIRED);
    }

    // ---------- full view ----------

    @Test
    void fullView_byOwner_includesOwnerName_withoutCheckingGrants() {
        loggedIn(OWNER_ID, "SELLER");
        fullViewData();

        FullPassportResponse view = service.fullView(CODE);

        assertThat(view.product().serialNumber()).isEqualTo("CN0XPS13-1001");
        assertThat(view.owner().id()).isEqualTo(OWNER_ID);
        assertThat(view.owner().name()).isEqualTo("Sami Seller");
        verify(grants, never()).hasActiveGrant(anyLong(), anyLong());
    }

    @Test
    void fullView_byAdmin_isAllowed() {
        loggedIn(1L, "ADMIN");
        fullViewData();

        assertThat(service.fullView(CODE).owner().id()).isEqualTo(OWNER_ID);
    }

    @Test
    void fullView_byActiveGrantee_isAllowed() {
        loggedIn(7L, "BUYER");
        when(grants.hasActiveGrant(PRODUCT_ID, 7L)).thenReturn(true);
        fullViewData();

        assertThat(service.fullView(CODE).product().id()).isEqualTo(PRODUCT_ID);
    }

    @Test
    void fullView_byStranger_isForbidden_andLoadsNoHistory() {
        loggedIn(42L, "BUYER");

        assertThatThrownBy(() -> service.fullView(CODE)).isInstanceOf(ForbiddenException.class);
        verify(serviceRecords, never()).listForProduct(anyLong(), any());
        verify(ownershipHistory, never()).historyFor(anyLong());
    }

    @Test
    void fullView_ownerAccountGone_showsOwnerIdWithoutName() {
        loggedIn(1L, "ADMIN");
        when(serviceRecords.listForProduct(eq(PRODUCT_ID), any())).thenReturn(Page.empty());
        when(users.findById(OWNER_ID)).thenReturn(Optional.empty());

        FullPassportResponse view = service.fullView(CODE);

        assertThat(view.owner().id()).isEqualTo(OWNER_ID);
        assertThat(view.owner().name()).isNull();
    }
}
