package com.lifeledger.ownership.domain;

/** The recipient declined. Terminal: nothing more can happen. */
final class RejectedState implements TransferState {

    static final RejectedState INSTANCE = new RejectedState();

    private RejectedState() {
    }

    @Override
    public TransferStatus status() {
        return TransferStatus.REJECTED;
    }
}
