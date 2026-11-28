package com.lifeledger.ownership.dto;

import com.lifeledger.ownership.domain.TransferStatus;

import java.time.Instant;

public record TransferResponse(
        Long id,
        Long productId,
        UserRef fromUser,
        UserRef toUser,
        TransferStatus status,
        Instant createdAt,
        Instant acceptedAt,
        Instant completedAt,
        Instant closedAt) {
}
