package com.lifeledger.ownership.domain;

import java.time.Instant;

/** Waiting for the recipient: they accept or reject, or the sender cancels. */
final class PendingState implements TransferState {

    static final PendingState INSTANCE = new PendingState();

    private PendingState() {
    }

    @Override
    public TransferStatus status() {
        return TransferStatus.PENDING;
    }

    @Override
    public void accept(OwnershipTransfer transfer, Instant now) {
        transfer.moveTo(TransferStatus.ACCEPTED, now);
    }

    @Override
    public void reject(OwnershipTransfer transfer, Instant now) {
        transfer.moveTo(TransferStatus.REJECTED, now);
    }

    @Override
    public void cancel(OwnershipTransfer transfer, Instant now) {
        transfer.moveTo(TransferStatus.CANCELLED, now);
    }
}
