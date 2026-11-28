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
import com.lifeledger.product.domain.ProductStatus;
import com.lifeledger.product.dto.ProductRequest;
import com.lifeledger.product.dto.ProductResponse;
import com.lifeledger.product.dto.ProductUpdateRequest;
import com.lifeledger.product.event.ProductRegisteredEvent;
import com.lifeledger.product.repository.ProductCategoryRepository;
import com.lifeledger.product.repository.ProductRepository;
import com.lifeledger.product.repository.ProductRepository.Filters;
import com.lifeledger.product.validation.ProductDraft;
import com.lifeledger.product.validation.ProductValidator;
import com.lifeledger.servicerecord.service.ServiceRecordQueryService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Business rules for products:
 * <ul>
 *   <li>only a SELLER registers products; the category's strategy validates the details and a
 *       random public code is generated;</li>
 *   <li>a serial number is unique per brand;</li>
 *   <li>the owner or an ADMIN can view and edit; archived products are read-only;</li>
 *   <li>deleting a product that has service records or transfers archives it instead.</li>
 * </ul>
 * Every change publishes an {@link AuditableEvent}.
 */
@Service
@Transactional(readOnly = true)
public class ProductService {

    public static final String ADMIN = "ADMIN";
    public static final String SELLER = "SELLER";
    static final String ENTITY = "Product";
    static final int MAX_CODE_ATTEMPTS = 5;

    private final ProductRepository products;
    private final ProductCategoryRepository categories;
    private final ProductValidator validator;
    private final PublicCodeGenerator codes;
    private final ServiceRecordQueryService serviceRecords;
    private final OwnershipTransferRepository transfers;
    private final CurrentUserProvider currentUser;
    private final ApplicationEventPublisher events;

    public ProductService(ProductRepository products, ProductCategoryRepository categories, ProductValidator validator,
                          PublicCodeGenerator codes, ServiceRecordQueryService serviceRecords,
                          OwnershipTransferRepository transfers, CurrentUserProvider currentUser,
                          ApplicationEventPublisher events) {
        this.products = products;
        this.categories = categories;
        this.validator = validator;
        this.codes = codes;
        this.serviceRecords = serviceRecords;
        this.transfers = transfers;
        this.currentUser = currentUser;
        this.events = events;
    }

    @Transactional
    public ProductResponse register(ProductRequest request) {
        AuthenticatedUser user = currentUser.currentUser();
        if (!user.roles().contains(SELLER)) {
            throw new ForbiddenException("Only sellers can register products");
        }
        ProductCategory category = categories.findByCodeIgnoreCase(request.categoryCode().trim())
                .orElseThrow(() -> new BusinessRuleException("Unknown category: " + request.categoryCode()));
        ProductDraft draft = draft(request.serialNumber(), request.brand(), request.model(), request.purchaseDate());
        validator.validate(category, draft);
        if (products.existsByBrandIgnoreCaseAndSerialNumberIgnoreCase(draft.brand(), draft.serialNumber())) {
            throw duplicateSerial(draft);
        }

        Product product = products.saveAndFlush(new Product(newPublicCode(), category, user.id(),
                draft.serialNumber(), draft.brand(), draft.model(), draft.purchaseDate()));

        events.publishEvent(new ProductRegisteredEvent(product.getId(), user.id(), product.getCreatedAt()));
        events.publishEvent(AuditableEvent.of(user.id(), "PRODUCT_REGISTERED", ENTITY, product.getId(),
                Map.of("publicCode", product.getPublicCode(), "category", category.getCode())));
        return ProductResponse.of(product);
    }

    /** The caller's own products, optionally filtered by text, category and status. */
    public Page<ProductResponse> listOwn(String search, String categoryCode, ProductStatus status, Pageable pageable) {
        Specification<Product> spec = Filters.ownedBy(currentUser.currentUserId());
        for (Specification<Product> filter : Arrays.asList(
                Filters.inCategory(categoryCode), Filters.withStatus(status), Filters.matching(search))) {
            if (filter != null) {
                spec = spec.and(filter);
            }
        }
        return products.findAll(spec, pageable).map(ProductResponse::of);
    }

    public ProductResponse get(Long id) {
        return ProductResponse.of(requireOwnerOrAdmin(id));
    }

    @Transactional
    public ProductResponse update(Long id, ProductUpdateRequest request) {
        Product product = requireOwnerOrAdmin(id);
        if (!product.isActive()) {
            throw new ConflictException("Product " + id + " is archived and cannot be changed");
        }
        ProductDraft draft = draft(request.serialNumber(), request.brand(), request.model(), request.purchaseDate());
        validator.validate(product.getCategory(), draft);
        if (products.existsByBrandIgnoreCaseAndSerialNumberIgnoreCaseAndIdNot(draft.brand(), draft.serialNumber(), id)) {
            throw duplicateSerial(draft);
        }

        Map<String, Object> changes = changes(product, draft);
        product.updateDetails(draft.serialNumber(), draft.brand(), draft.model(), draft.purchaseDate());
        products.flush();

        events.publishEvent(AuditableEvent.of(currentUser.currentUserId(), "PRODUCT_UPDATED", ENTITY, id, changes));
        return ProductResponse.of(product);
    }

    /**
     * Hard-deletes a product without history; archives one that has service records or ownership
     * transfers, so its passport stays readable.
     *
     * @return true if the product was archived, false if it was deleted
     */
    @Transactional
    public boolean delete(Long id) {
        Product product = requireOwned(id);
        Long userId = currentUser.currentUserId();
        if (!product.isActive()) {
            throw new ConflictException("Product " + id + " is already archived");
        }
        if (hasHistory(id)) {
            product.archive();
            products.flush();
            events.publishEvent(AuditableEvent.of(userId, "PRODUCT_ARCHIVED", ENTITY, id,
                    Map.of("publicCode", product.getPublicCode())));
            return true;
        }
        products.delete(product);
        products.flush();
        events.publishEvent(AuditableEvent.of(userId, "PRODUCT_DELETED", ENTITY, id,
                Map.of("publicCode", product.getPublicCode())));
        return false;
    }

    /**
     * Sets the new owner. Called by M3 when an ownership transfer completes, inside that
     * transaction; the caller has already checked who may do this.
     */
    @Transactional
    public void changeOwner(Long productId, Long newOwnerId) {
        Product product = products.findById(productId).orElseThrow(() -> NotFoundException.of(ENTITY, productId));
        product.changeOwner(newOwnerId);
    }

    /** No access check: for other modules' adapters (e.g. M3's ProductDirectory). */
    public Optional<Product> findById(Long id) {
        return products.findById(id);
    }

    /** No access check: the public passport decides what to show. */
    public Optional<Product> findByPublicCode(String publicCode) {
        return products.findByPublicCode(publicCode.trim().toUpperCase());
    }

    /**
     * @throws NotFoundException  if the product does not exist (404)
     * @throws ForbiddenException if the logged-in user is not its owner (403)
     */
    public Product requireOwned(Long id) {
        Product product = load(id);
        if (!product.isOwnedBy(currentUser.currentUserId())) {
            throw new ForbiddenException("Only the owner of product " + id + " can do this");
        }
        return product;
    }

    /** Like {@link #requireOwned} but an ADMIN passes too. */
    public Product requireOwnerOrAdmin(Long id) {
        Product product = load(id);
        AuthenticatedUser user = currentUser.currentUser();
        if (!product.isOwnedBy(user.id()) && !user.roles().contains(ADMIN)) {
            throw new ForbiddenException("Only the owner of product " + id + " or an admin can do this");
        }
        return product;
    }

    private Product load(Long id) {
        return products.findById(id).orElseThrow(() -> NotFoundException.of(ENTITY, id));
    }

    private boolean hasHistory(Long productId) {
        return serviceRecords.hasHistory(productId) || transfers.existsByProductId(productId);
    }

    private String newPublicCode() {
        for (int attempt = 0; attempt < MAX_CODE_ATTEMPTS; attempt++) {
            String code = codes.next();
            if (!products.existsByPublicCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Could not generate a unique public code");
    }

    private static ProductDraft draft(String serialNumber, String brand, String model, LocalDate purchaseDate) {
        return new ProductDraft(serialNumber.trim().toUpperCase(), brand.trim(), model.trim(), purchaseDate);
    }

    private static ConflictException duplicateSerial(ProductDraft draft) {
        return new ConflictException("A %s product with serial number %s is already registered"
                .formatted(draft.brand(), draft.serialNumber()));
    }

    /** Old values of the fields that change, for the audit trail. */
    private static Map<String, Object> changes(Product product, ProductDraft draft) {
        Map<String, Object> changed = new HashMap<>();
        if (!product.getSerialNumber().equals(draft.serialNumber())) {
            changed.put("oldSerialNumber", product.getSerialNumber());
        }
        if (!product.getBrand().equals(draft.brand())) {
            changed.put("oldBrand", product.getBrand());
        }
        if (!product.getModel().equals(draft.model())) {
            changed.put("oldModel", product.getModel());
        }
        if (product.getPurchaseDate() != null && !product.getPurchaseDate().equals(draft.purchaseDate())) {
            changed.put("oldPurchaseDate", product.getPurchaseDate().toString());
        }
        return changed;
    }
}
