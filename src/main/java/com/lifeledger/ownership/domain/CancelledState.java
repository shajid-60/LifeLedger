package com.lifeledger.ownership.domain;

/** The sender withdrew the transfer. Terminal: nothing more can happen. */
final class CancelledState implements TransferState {

    static final CancelledState INSTANCE = new CancelledState();

    private CancelledState() {
    }

    @Override
    public TransferStatus status() {
        return TransferStatus.CANCELLED;
    }
}
