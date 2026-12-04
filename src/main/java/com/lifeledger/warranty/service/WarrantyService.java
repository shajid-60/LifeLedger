package com.lifeledger.warranty.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.common.exception.ConflictException;
import com.lifeledger.common.exception.ForbiddenException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.AuthenticatedUser;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.passport.service.AccessGrantService;
import com.lifeledger.product.domain.Product;
import com.lifeledger.product.service.ProductService;
import com.lifeledger.warranty.domain.Warranty;
import com.lifeledger.warranty.dto.WarrantyRequest;
import com.lifeledger.warranty.dto.WarrantyResponse;
import com.lifeledger.warranty.repository.WarrantyRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Warranties of a product. The owner adds, edits and deletes them (not on archived products);
 * the owner, a holder of an active access grant and ADMIN can read them.
 */
@Service
@Transactional(readOnly = true)
public class WarrantyService {

    static final String ENTITY = "Warranty";

    private final WarrantyRepository warranties;
    private final ProductService products;
    private final AccessGrantService grants;
    private final CurrentUserProvider currentUser;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public WarrantyService(WarrantyRepository warranties, ProductService products, AccessGrantService grants,
                           CurrentUserProvider currentUser, ApplicationEventPublisher events, Clock clock) {
        this.warranties = warranties;
        this.products = products;
        this.grants = grants;
        this.currentUser = currentUser;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public WarrantyResponse create(Long productId, WarrantyRequest request) {
        Product product = requireEditable(productId);
        Warranty warranty = warranties.saveAndFlush(new Warranty(product.getId(), request.provider().trim(),
                request.startDate(), request.endDate(), blankToNull(request.terms())));
        publish("WARRANTY_ADDED", warranty);
        return toResponse(warranty);
    }

    /** Newest first; owner, share holder or ADMIN. */
    public List<WarrantyResponse> list(Long productId) {
        Product product = products.findById(productId).orElseThrow(() -> NotFoundException.of("Product", productId));
        AuthenticatedUser user = currentUser.currentUser();
        boolean allowed = product.isOwnedBy(user.id())
                || user.roles().contains(ProductService.ADMIN)
                || grants.hasActiveGrant(productId, user.id());
        if (!allowed) {
            throw new ForbiddenException("You may not view the warranties of product " + productId);
        }
        return warranties.findByProductIdOrderByStartDateDescIdDesc(productId).stream().map(this::toResponse).toList();
    }

    @Transactional
    public WarrantyResponse update(Long productId, Long warrantyId, WarrantyRequest request) {
        requireEditable(productId);
        Warranty warranty = load(productId, warrantyId);
        warranty.update(request.provider().trim(), request.startDate(), request.endDate(),
                blankToNull(request.terms()));
        warranties.flush();
        publish("WARRANTY_UPDATED", warranty);
        return toResponse(warranty);
    }

    @Transactional
    public void delete(Long productId, Long warrantyId) {
        requireEditable(productId);
        Warranty warranty = load(productId, warrantyId);
        warranties.delete(warranty);
        publish("WARRANTY_DELETED", warranty);
    }

    /** No access check: for M3's timeline adapter and the passport views. */
    public List<Warranty> findByProduct(Long productId) {
        return warranties.findByProductIdOrderByStartDateDescIdDesc(productId);
    }

    private Product requireEditable(Long productId) {
        Product product = products.requireOwned(productId);
        if (!product.isActive()) {
            throw new ConflictException("Product " + productId + " is archived; its warranties cannot change");
        }
        return product;
    }

    private Warranty load(Long productId, Long warrantyId) {
        return warranties.findByIdAndProductId(warrantyId, productId)
                .orElseThrow(() -> NotFoundException.of(ENTITY, warrantyId));
    }

    private WarrantyResponse toResponse(Warranty warranty) {
        return WarrantyResponse.of(warranty, LocalDate.now(clock));
    }

    private void publish(String action, Warranty warranty) {
        events.publishEvent(AuditableEvent.of(currentUser.currentUserId(), action, ENTITY, warranty.getId(),
                Map.of("productId", warranty.getProductId(), "provider", warranty.getProvider())));
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
