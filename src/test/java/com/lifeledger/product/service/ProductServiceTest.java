package com.lifeledger.product.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.common.exception.BusinessRuleException;
import com.lifeledger.common.exception.ConflictException;
import com.lifeledger.common.exception.ForbiddenException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.AuthenticatedUser;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.ownership.repository.OwnershipTransferRepository;
import com.lifeledger.product.domain.Product;
import com.lifeledger.product.domain.ProductCategory;
import com.lifeledger.product.dto.ProductRequest;
import com.lifeledger.product.dto.ProductResponse;
import com.lifeledger.product.dto.ProductUpdateRequest;
import com.lifeledger.product.event.ProductRegisteredEvent;
import com.lifeledger.product.repository.ProductCategoryRepository;
import com.lifeledger.product.repository.ProductRepository;
import com.lifeledger.product.validation.ProductDraft;
import com.lifeledger.product.validation.ProductValidator;
import com.lifeledger.servicerecord.service.ServiceRecordQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ProductService rules without a database: who may register and change products, category validation,
 * unique serials and public codes, archive-instead-of-delete, and the audit events.
 */
@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    private static final long SELLER_ID = 3L;
    private static final long PRODUCT_ID = 5L;

    @Mock private ProductRepository products;
    @Mock private ProductCategoryRepository categories;
    @Mock private ProductValidator validator;
    @Mock private PublicCodeGenerator codes;
    @Mock private ServiceRecordQueryService serviceRecords;
    @Mock private OwnershipTransferRepository transfers;
    @Mock private CurrentUserProvider currentUser;
    @Mock private ApplicationEventPublisher events;
    @InjectMocks private ProductService service;

    private ProductCategory laptop;

    @BeforeEach
    void setUp() {
        laptop = mock(ProductCategory.class);
        lenient().when(laptop.getCode()).thenReturn("LAPTOP");
    }

    private void loggedIn(long id, String... roles) {
        lenient().when(currentUser.currentUser()).thenReturn(new AuthenticatedUser(id, "user" + id + "@example.com", Set.of(roles)));
        lenient().when(currentUser.currentUserId()).thenReturn(id);
    }

    private Product product(long ownerId) {
        Product product = new Product("LL7K2M9QXH4R", laptop, ownerId, "CN0XPS13-1001", "Dell", "XPS 13",
                LocalDate.of(2025, 3, 10));
        ReflectionTestUtils.setField(product, "id", PRODUCT_ID);
        return product;
    }

    private static ProductRequest request() {
        return new ProductRequest("laptop ", " cn0xps13-1001 ", " Dell ", " XPS 13 ", LocalDate.of(2025, 3, 10));
    }

    private void savesWithId() {
        when(products.saveAndFlush(any(Product.class))).thenAnswer(inv -> {
            Product saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", PRODUCT_ID);
            return saved;
        });
    }

    private List<Object> publishedEvents(int count) {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(events, times(count)).publishEvent(captor.capture());
        return captor.getAllValues();
    }

    // ---------- register ----------

    @Test
    void register_bySeller_normalisesValidatesSavesAndPublishesEvents() {
        loggedIn(SELLER_ID, "SELLER");
        when(categories.findByCodeIgnoreCase("laptop")).thenReturn(Optional.of(laptop));
        when(codes.next()).thenReturn("LL7K2M9QXH4R");
        savesWithId();

        ProductResponse response = service.register(request());

        ArgumentCaptor<ProductDraft> draft = ArgumentCaptor.forClass(ProductDraft.class);
        verify(validator).validate(eq(laptop), draft.capture());
        assertThat(draft.getValue().serialNumber()).isEqualTo("CN0XPS13-1001");
        assertThat(draft.getValue().brand()).isEqualTo("Dell");
        assertThat(response.id()).isEqualTo(PRODUCT_ID);
        assertThat(response.publicCode()).isEqualTo("LL7K2M9QXH4R");
        assertThat(response.ownerId()).isEqualTo(SELLER_ID);

        List<Object> published = publishedEvents(2);
        assertThat(published.get(0)).isInstanceOf(ProductRegisteredEvent.class);
        AuditableEvent audit = (AuditableEvent) published.get(1);
        assertThat(audit.action()).isEqualTo("PRODUCT_REGISTERED");
        assertThat(audit.entityId()).isEqualTo(PRODUCT_ID);
        assertThat(audit.details()).containsEntry("category", "LAPTOP");
    }

    @Test
    void register_byBuyer_isForbidden_andSavesNothing() {
        loggedIn(7L, "BUYER");

        assertThatThrownBy(() -> service.register(request())).isInstanceOf(ForbiddenException.class);
        verify(products, never()).saveAndFlush(any());
    }

    @Test
    void register_unknownCategory_isABusinessRuleError() {
        loggedIn(SELLER_ID, "SELLER");
        when(categories.findByCodeIgnoreCase(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.register(request()))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Unknown category");
    }

    @Test
    void register_brokenCategoryRule_stopsBeforeSaving() {
        loggedIn(SELLER_ID, "SELLER");
        when(categories.findByCodeIgnoreCase("laptop")).thenReturn(Optional.of(laptop));
        doThrow(new BusinessRuleException("Laptop serial number must contain at least one digit"))
                .when(validator).validate(eq(laptop), any());

        assertThatThrownBy(() -> service.register(request())).isInstanceOf(BusinessRuleException.class);
        verify(products, never()).saveAndFlush(any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void register_sameBrandAndSerial_isAConflict() {
        loggedIn(SELLER_ID, "SELLER");
        when(categories.findByCodeIgnoreCase("laptop")).thenReturn(Optional.of(laptop));
        when(products.existsByBrandIgnoreCaseAndSerialNumberIgnoreCase("Dell", "CN0XPS13-1001")).thenReturn(true);

        assertThatThrownBy(() -> service.register(request()))
                .isInstanceOf(ConflictException.class).hasMessageContaining("CN0XPS13-1001");
    }

    @Test
    void register_retriesWhenAPublicCodeIsTaken() {
        loggedIn(SELLER_ID, "SELLER");
        when(categories.findByCodeIgnoreCase("laptop")).thenReturn(Optional.of(laptop));
        when(codes.next()).thenReturn("LLTAKEN00001", "LLFREE000002");
        when(products.existsByPublicCode("LLTAKEN00001")).thenReturn(true);
        savesWithId();

        assertThat(service.register(request()).publicCode()).isEqualTo("LLFREE000002");
    }

    @Test
    void register_givesUpAfterFiveTakenPublicCodes() {
        loggedIn(SELLER_ID, "SELLER");
        when(categories.findByCodeIgnoreCase("laptop")).thenReturn(Optional.of(laptop));
        when(codes.next()).thenReturn("LLTAKEN00001");
        when(products.existsByPublicCode("LLTAKEN00001")).thenReturn(true);

        assertThatThrownBy(() -> service.register(request())).isInstanceOf(IllegalStateException.class);
        verify(codes, times(ProductService.MAX_CODE_ATTEMPTS)).next();
    }

    // ---------- view and update ----------

    @Test
    void get_byStranger_isForbidden_byAdmin_isAllowed() {
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product(SELLER_ID)));

        loggedIn(99L, "BUYER");
        assertThatThrownBy(() -> service.get(PRODUCT_ID)).isInstanceOf(ForbiddenException.class);

        loggedIn(1L, "ADMIN");
        assertThat(service.get(PRODUCT_ID).id()).isEqualTo(PRODUCT_ID);
    }

    @Test
    void get_unknownProduct_isNotFound() {
        loggedIn(SELLER_ID, "SELLER");
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(PRODUCT_ID)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void update_changesDetails_andAuditsTheOldValues() {
        loggedIn(SELLER_ID, "SELLER");
        Product product = product(SELLER_ID);
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product));

        service.update(PRODUCT_ID, new ProductUpdateRequest("CN0XPS13-2002", "Dell", "XPS 13 Plus", LocalDate.of(2025, 3, 10)));

        assertThat(product.getSerialNumber()).isEqualTo("CN0XPS13-2002");
        assertThat(product.getModel()).isEqualTo("XPS 13 Plus");
        AuditableEvent audit = (AuditableEvent) publishedEvents(1).get(0);
        assertThat(audit.action()).isEqualTo("PRODUCT_UPDATED");
        assertThat(audit.details()).containsEntry("oldSerialNumber", "CN0XPS13-1001")
                .containsEntry("oldModel", "XPS 13").doesNotContainKey("oldBrand");
    }

    @Test
    void update_archivedProduct_isAConflict() {
        loggedIn(SELLER_ID, "SELLER");
        Product product = product(SELLER_ID);
        product.archive();
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> service.update(PRODUCT_ID,
                new ProductUpdateRequest("CN0XPS13-1001", "Dell", "XPS 13", null)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("archived");
    }

    @Test
    void update_toASerialAnotherProductHas_isAConflict() {
        loggedIn(SELLER_ID, "SELLER");
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product(SELLER_ID)));
        when(products.existsByBrandIgnoreCaseAndSerialNumberIgnoreCaseAndIdNot("Dell", "CN0XPS13-2002", PRODUCT_ID))
                .thenReturn(true);

        assertThatThrownBy(() -> service.update(PRODUCT_ID,
                new ProductUpdateRequest("CN0XPS13-2002", "Dell", "XPS 13", null)))
                .isInstanceOf(ConflictException.class);
    }

    // ---------- delete ----------

    @Test
    void delete_productWithServiceHistory_isArchivedNotDeleted() {
        loggedIn(SELLER_ID, "SELLER");
        Product product = product(SELLER_ID);
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product));
        when(serviceRecords.hasHistory(PRODUCT_ID)).thenReturn(true);

        assertThat(service.delete(PRODUCT_ID)).isTrue();

        assertThat(product.isActive()).isFalse();
        verify(products, never()).delete(any(Product.class));
        assertThat(((AuditableEvent) publishedEvents(1).get(0)).action()).isEqualTo("PRODUCT_ARCHIVED");
    }

    @Test
    void delete_productWithPastTransfers_isArchived() {
        loggedIn(SELLER_ID, "SELLER");
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product(SELLER_ID)));
        when(transfers.existsByProductId(PRODUCT_ID)).thenReturn(true);

        assertThat(service.delete(PRODUCT_ID)).isTrue();
        verify(products, never()).delete(any(Product.class));
    }

    @Test
    void delete_productWithoutHistory_isDeleted() {
        loggedIn(SELLER_ID, "SELLER");
        Product product = product(SELLER_ID);
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product));

        assertThat(service.delete(PRODUCT_ID)).isFalse();

        verify(products).delete(product);
        assertThat(((AuditableEvent) publishedEvents(1).get(0)).action()).isEqualTo("PRODUCT_DELETED");
    }

    @Test
    void delete_byAdminWhoIsNotTheOwner_isForbidden() {
        loggedIn(1L, "ADMIN");
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product(SELLER_ID)));

        assertThatThrownBy(() -> service.delete(PRODUCT_ID)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void delete_alreadyArchived_isAConflict() {
        loggedIn(SELLER_ID, "SELLER");
        Product product = product(SELLER_ID);
        product.archive();
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> service.delete(PRODUCT_ID)).isInstanceOf(ConflictException.class);
    }

    // ---------- ownership ----------

    @Test
    void changeOwner_movesTheProductToTheNewOwner() {
        Product product = product(SELLER_ID);
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product));

        service.changeOwner(PRODUCT_ID, 7L);

        assertThat(product.isOwnedBy(7L)).isTrue();
        assertThat(product.isOwnedBy(SELLER_ID)).isFalse();
    }

    @Test
    void findByPublicCode_trimsAndUpperCasesTheCode() {
        service.findByPublicCode("  ll7k2m9qxh4r ");

        verify(products).findByPublicCode("LL7K2M9QXH4R");
    }
}
