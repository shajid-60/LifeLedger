package com.lifeledger.ownership.domain;

import com.lifeledger.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Objects;

/**
 * A request to hand a product from its current owner to another user. The allowed actions
 * depend on {@link #getStatus()} and are decided by the matching {@link TransferState}
 * (State pattern): call {@link #accept}, {@link #reject}, {@link #cancel} or {@link #complete}
 * and the state either moves the transfer on or throws {@link InvalidStateTransitionException}.
 */
@Getter
@Entity
@Table(name = "ownership_transfers")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OwnershipTransfer extends BaseEntity {

    @Column(name = "product_id", nullable = false, updatable = false)
    private Long productId;

    @Column(name = "from_user_id", nullable = false, updatable = false)
    private Long fromUserId;

    @Column(name = "to_user_id", nullable = false, updatable = false)
    private Long toUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransferStatus status;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    /** When the transfer reached a final state (completed, rejected or cancelled). */
    @Column(name = "closed_at")
    private Instant closedAt;

    public OwnershipTransfer(Long productId, Long fromUserId, Long toUserId) {
        if (Objects.equals(fromUserId, toUserId)) {
            throw new IllegalArgumentException("A product cannot be transferred to its current owner");
        }
        this.productId = Objects.requireNonNull(productId);
        this.fromUserId = Objects.requireNonNull(fromUserId);
        this.toUserId = Objects.requireNonNull(toUserId);
        this.status = TransferStatus.PENDING;
    }

    public TransferState state() {
        return status.state();
    }

    public void accept(Instant now) {
        state().accept(this, now);
    }

    public void reject(Instant now) {
        state().reject(this, now);
    }

    public void cancel(Instant now) {
        state().cancel(this, now);
    }

    public void complete(Instant now) {
        state().complete(this, now);
    }

    public boolean isSender(Long userId) {
        return fromUserId.equals(userId);
    }

    public boolean isRecipient(Long userId) {
        return toUserId.equals(userId);
    }

    /** Called only by the state objects, which have already checked the transition is legal. */
    void moveTo(TransferStatus next, Instant now) {
        this.status = next;
        switch (next) {
            case ACCEPTED -> this.acceptedAt = now;
            case COMPLETED -> {
                this.completedAt = now;
                this.closedAt = now;
            }
            case REJECTED, CANCELLED -> this.closedAt = now;
            case PENDING -> throw new IllegalStateException("A transfer never moves back to PENDING");
        }
    }
}
