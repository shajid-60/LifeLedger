package com.lifeledger.auth.dto;

import java.time.Instant;

/**
 * Login result. Send {@code accessToken} as {@code Authorization: Bearer <accessToken>}.
 *
 * @param expiresIn seconds until the token expires
 */
public record TokenResponse(String accessToken, String tokenType, long expiresIn, Instant expiresAt,
                            ProfileResponse user) {
}
