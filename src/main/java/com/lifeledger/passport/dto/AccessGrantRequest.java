package com.lifeledger.passport.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * Body of {@code POST /products/{id}/access-grants}.
 *
 * @param granteeEmail email of a BUYER account
 * @param expiresAt    optional; defaults to 30 days from now, at most 365 days ahead
 */
public record AccessGrantRequest(
        @NotBlank @Email @Size(max = 255) String granteeEmail,
        @Future Instant expiresAt) {
}
