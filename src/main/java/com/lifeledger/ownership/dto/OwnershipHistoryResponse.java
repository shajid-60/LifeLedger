package com.lifeledger.ownership.dto;

import java.time.Instant;

/** One ownership period; {@code ownedTo == null} means current owner. */
public record OwnershipHistoryResponse(UserRef owner, Instant ownedFrom, Instant ownedTo) {
}
