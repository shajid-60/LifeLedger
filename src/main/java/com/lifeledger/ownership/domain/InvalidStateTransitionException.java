package com.lifeledger.ownership.domain;

import com.lifeledger.common.exception.ConflictException;

/**
 * The action is not allowed in the transfer's current state (HTTP 409),
 * e.g. "Cannot complete a transfer in state PENDING".
 */
public class InvalidStateTransitionException extends ConflictException {

    public InvalidStateTransitionException(TransferAction action, TransferStatus current) {
        super("Cannot " + action.verb() + " a transfer in state " + current);
    }
}
