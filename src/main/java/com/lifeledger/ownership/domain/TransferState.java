package com.lifeledger.ownership.domain;

import java.time.Instant;

/**
 * State pattern: each transfer status is an object that knows which actions it allows and which
 * status each action leads to. {@link OwnershipTransfer} delegates every action to its current
 * state, so the transition rules live in one small class per state instead of in if/else chains.
 *
 * <pre>
 * PENDING  --accept-->   ACCEPTED   (recipient)
 * PENDING  --reject-->   REJECTED   (recipient)
 * PENDING  --cancel-->   CANCELLED  (sender)
 * ACCEPTED --cancel-->   CANCELLED  (sender)
 * ACCEPTED --complete--> COMPLETED  (sender)
 * </pre>
 *
 * Every other action throws {@link InvalidStateTransitionException} (HTTP 409). The default
 * methods below reject everything; each state overrides only what it allows.
 *
 * <p>Singleton pattern: a state object holds no data (the transfer passes itself in), so each
 * state class has exactly one shared instance ({@code PendingState.INSTANCE}, private
 * constructor), handed out by {@link TransferStatus#state()}. Thousands of transfers share five
 * objects instead of creating a new one every time a row is loaded.
 */
public interface TransferState {

    TransferStatus status();

    default void accept(OwnershipTransfer transfer, Instant now) {
        throw new InvalidStateTransitionException(TransferAction.ACCEPT, status());
    }

    default void reject(OwnershipTransfer transfer, Instant now) {
        throw new InvalidStateTransitionException(TransferAction.REJECT, status());
    }

    default void cancel(OwnershipTransfer transfer, Instant now) {
        throw new InvalidStateTransitionException(TransferAction.CANCEL, status());
    }

    default void complete(OwnershipTransfer transfer, Instant now) {
        throw new InvalidStateTransitionException(TransferAction.COMPLETE, status());
    }
}
