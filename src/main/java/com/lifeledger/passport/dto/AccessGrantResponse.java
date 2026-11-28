package com.lifeledger.passport.dto;

import com.lifeledger.passport.domain.GrantStatus;

import java.time.Instant;

public record AccessGrantResponse(
        Long id,
        Long productId,
        Grantee grantee,
        Instant expiresAt,
        Instant revokedAt,
        GrantStatus status,
        Instant createdAt) {

    /** {@code name} and {@code email} are null if the user no longer exists. */
    public record Grantee(Long id, String name, String email) {
    }
}
