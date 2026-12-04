package com.lifeledger.passport.domain;

import com.lifeledger.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Objects;

/**
 * The owner lets one buyer see a product's full passport until {@code expiresAt}. A grant is
 * never deleted: revoking sets {@code revokedAt}, and all grants are revoked when the product
 * changes owner.
 */
@Getter
@Entity
@Table(name = "product_access_grants")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductAccessGrant extends BaseEntity {

    @Column(name = "product_id", nullable = false, updatable = false)
    private Long productId;

    @Column(name = "grantee_id", nullable = false, updatable = false)
    private Long granteeId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    public ProductAccessGrant(Long productId, Long granteeId, Instant expiresAt) {
        this.productId = Objects.requireNonNull(productId);
        this.granteeId = Objects.requireNonNull(granteeId);
        this.expiresAt = Objects.requireNonNull(expiresAt);
    }

    public GrantStatus statusAt(Instant now) {
        if (revokedAt != null) {
            return GrantStatus.REVOKED;
        }
        return now.isBefore(expiresAt) ? GrantStatus.ACTIVE : GrantStatus.EXPIRED;
    }

    public boolean isActiveAt(Instant now) {
        return statusAt(now) == GrantStatus.ACTIVE;
    }

    public void revoke(Instant now) {
        if (revokedAt != null) {
            throw new IllegalStateException("Access grant is already revoked");
        }
        revokedAt = now;
    }
}
