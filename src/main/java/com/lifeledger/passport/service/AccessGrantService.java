package com.lifeledger.passport.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.common.exception.BusinessRuleException;
import com.lifeledger.common.exception.ConflictException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.lookup.UserDirectory;
import com.lifeledger.lookup.UserInfo;
import com.lifeledger.passport.ProductAccessService;
import com.lifeledger.passport.domain.ProductAccessGrant;
import com.lifeledger.passport.dto.AccessGrantRequest;
import com.lifeledger.passport.dto.AccessGrantResponse;
import com.lifeledger.passport.repository.ProductAccessGrantRepository;
import com.lifeledger.product.domain.Product;
import com.lifeledger.product.service.ProductService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Sharing a product's full passport with a buyer:
 * <ul>
 *   <li>only the owner grants, lists and revokes, and only to a BUYER account other than themselves;</li>
 *   <li>a grant lasts {@link #DEFAULT_DURATION} unless the owner picks an expiry (at most {@link #MAX_DURATION});</li>
 *   <li>a buyer has at most one active grant per product;</li>
 *   <li>every grant is revoked when the product changes owner ({@link #revokeAll}).</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class AccessGrantService implements ProductAccessService {

    public static final Duration DEFAULT_DURATION = Duration.ofDays(30);
    public static final Duration MAX_DURATION = Duration.ofDays(365);
    static final String BUYER = "BUYER";
    static final String ENTITY = "ProductAccessGrant";

    private final ProductAccessGrantRepository grants;
    private final ProductService products;
    private final UserDirectory users;
    private final CurrentUserProvider currentUser;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public AccessGrantService(ProductAccessGrantRepository grants, ProductService products, UserDirectory users,
                              CurrentUserProvider currentUser, ApplicationEventPublisher events, Clock clock) {
        this.grants = grants;
        this.products = products;
        this.users = users;
        this.currentUser = currentUser;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public AccessGrantResponse grant(Long productId, AccessGrantRequest request) {
        Product product = products.requireOwned(productId);
        Instant now = clock.instant();
        Instant expiresAt = request.expiresAt() == null ? now.plus(DEFAULT_DURATION) : request.expiresAt();
        if (!expiresAt.isAfter(now)) {
            throw new BusinessRuleException("expiresAt must be in the future");
        }
        if (expiresAt.isAfter(now.plus(MAX_DURATION))) {
            throw new BusinessRuleException("An access grant can last at most " + MAX_DURATION.toDays() + " days");
        }
        UserInfo grantee = users.findByEmail(request.granteeEmail())
                .orElseThrow(() -> new NotFoundException("No user with email " + request.granteeEmail().trim()));
        if (product.isOwnedBy(grantee.id())) {
            throw new BusinessRuleException("You already own this product");
        }
        if (!grantee.enabled() || !users.hasRole(grantee.id(), BUYER)) {
            throw new BusinessRuleException("Full history can only be shared with an active BUYER account");
        }
        if (grants.existsByProductIdAndGranteeIdAndRevokedAtIsNullAndExpiresAtAfter(productId, grantee.id(), now)) {
            throw new ConflictException(grantee.email() + " already has active access to this product");
        }

        ProductAccessGrant grant = grants.saveAndFlush(new ProductAccessGrant(productId, grantee.id(), expiresAt));
        events.publishEvent(AuditableEvent.of(currentUser.currentUserId(), "ACCESS_GRANTED", ENTITY, grant.getId(),
                Map.of("productId", productId, "granteeId", grantee.id(), "expiresAt", expiresAt.toString())));
        return toResponse(grant, Map.of(grantee.id(), grantee), now);
    }

    /** Every grant of the product, newest first, with its status; owner only. */
    public List<AccessGrantResponse> list(Long productId) {
        products.requireOwned(productId);
        List<ProductAccessGrant> all = grants.findByProductIdOrderByCreatedAtDescIdDesc(productId);
        Map<Long, UserInfo> grantees = users.findAllById(
                all.stream().map(ProductAccessGrant::getGranteeId).collect(Collectors.toSet()));
        Instant now = clock.instant();
        return all.stream().map(grant -> toResponse(grant, grantees, now)).toList();
    }

    @Transactional
    public void revoke(Long productId, Long grantId) {
        products.requireOwned(productId);
        ProductAccessGrant grant = grants.findByIdAndProductId(grantId, productId)
                .orElseThrow(() -> NotFoundException.of("Access grant", grantId));
        if (grant.getRevokedAt() != null) {
            throw new ConflictException("Access grant " + grantId + " is already revoked");
        }
        grant.revoke(clock.instant());
        events.publishEvent(AuditableEvent.of(currentUser.currentUserId(), "ACCESS_REVOKED", ENTITY, grantId,
                Map.of("productId", productId, "granteeId", grant.getGranteeId())));
    }

    /**
     * Revokes every open grant of the product. Called by M3 when an ownership transfer completes,
     * inside that transaction.
     *
     * @return how many grants were revoked
     */
    @Transactional
    public int revokeAll(Long productId) {
        Instant now = clock.instant();
        List<ProductAccessGrant> open = grants.findByProductIdAndRevokedAtIsNull(productId);
        open.forEach(grant -> grant.revoke(now));
        return open.size();
    }

    /** True if the user holds an active grant for the product. */
    public boolean hasActiveGrant(Long productId, Long userId) {
        return grants.existsByProductIdAndGranteeIdAndRevokedAtIsNullAndExpiresAtAfter(productId, userId,
                clock.instant());
    }

    @Override
    public boolean canViewHistory(Long productId, Long userId) {
        return products.findById(productId)
                .map(product -> product.isOwnedBy(userId) || hasActiveGrant(productId, userId))
                .orElse(false);
    }

    private static AccessGrantResponse toResponse(ProductAccessGrant grant, Map<Long, UserInfo> grantees, Instant now) {
        UserInfo user = grantees.get(grant.getGranteeId());
        var grantee = new AccessGrantResponse.Grantee(grant.getGranteeId(),
                user == null ? null : user.name(), user == null ? null : user.email());
        return new AccessGrantResponse(grant.getId(), grant.getProductId(), grantee, grant.getExpiresAt(),
                grant.getRevokedAt(), grant.statusAt(now), grant.getCreatedAt());
    }
}
