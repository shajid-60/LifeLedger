package com.lifeledger.ownership.domain;

/**
 * Persisted status of a transfer (ck_ownership_transfers_status). Each value maps to the
 * {@link TransferState} object that decides which actions are allowed in it.
 */
public enum TransferStatus {
    PENDING(PendingState.INSTANCE),
    ACCEPTED(AcceptedState.INSTANCE),
    COMPLETED(CompletedState.INSTANCE),
    REJECTED(RejectedState.INSTANCE),
    CANCELLED(CancelledState.INSTANCE);

    private final TransferState state;

    TransferStatus(TransferState state) {
        this.state = state;
    }

    public TransferState state() {
        return state;
    }

    /** PENDING and ACCEPTED are open; a product can have at most one open transfer. */
    public boolean isOpen() {
        return this == PENDING || this == ACCEPTED;
    }
}
