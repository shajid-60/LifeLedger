package com.lifeledger.ownership.domain;

/** The four things a user can do to a transfer after it is created. */
public enum TransferAction {
    ACCEPT,
    REJECT,
    CANCEL,
    COMPLETE;

    public String verb() {
        return name().toLowerCase();
    }
}
