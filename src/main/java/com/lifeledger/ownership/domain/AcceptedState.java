package com.lifeledger.ownership.domain;

import java.time.Instant;

/** The recipient agreed: the sender completes the hand-over or cancels it. */
final class AcceptedState implements TransferState {

    static final AcceptedState INSTANCE = new AcceptedState();

    private AcceptedState() {
    }

    @Override
    public TransferStatus status() {
        return TransferStatus.ACCEPTED;
    }

    @Override
    public void cancel(OwnershipTransfer transfer, Instant now) {
        transfer.moveTo(TransferStatus.CANCELLED, now);
    }

    @Override
    public void complete(OwnershipTransfer transfer, Instant now) {
        transfer.moveTo(TransferStatus.COMPLETED, now);
    }
}
