package com.lifeledger.ownership.domain;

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
 * One owner's period of ownership. The current owner's row has {@code ownedTo == null};
 * the database allows only one such row per product (ux_ownership_history_current).
 */
@Getter
@Entity
@Table(name = "ownership_history")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OwnershipHistory extends BaseEntity {

    @Column(name = "product_id", nullable = false, updatable = false)
    private Long productId;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private Long ownerId;

    @Column(name = "owned_from", nullable = false, updatable = false)
    private Instant ownedFrom;

    @Column(name = "owned_to")
    private Instant ownedTo;

    public OwnershipHistory(Long productId, Long ownerId, Instant ownedFrom) {
        this.productId = Objects.requireNonNull(productId);
        this.ownerId = Objects.requireNonNull(ownerId);
        this.ownedFrom = Objects.requireNonNull(ownedFrom);
    }

    public boolean isCurrent() {
        return ownedTo == null;
    }

    public void close(Instant when) {
        if (!isCurrent()) {
            throw new IllegalStateException("Ownership period is already closed");
        }
        this.ownedTo = when.isBefore(ownedFrom) ? ownedFrom : when;
    }
}
