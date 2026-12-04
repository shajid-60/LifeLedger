package com.lifeledger.ownership.domain;

/** Ownership has moved to the recipient. Terminal: nothing more can happen. */
final class CompletedState implements TransferState {

    static final CompletedState INSTANCE = new CompletedState();

    private CompletedState() {
    }

    @Override
    public TransferStatus status() {
        return TransferStatus.COMPLETED;
    }
}
