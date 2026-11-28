package com.lifeledger.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Objects;

/**
 * A logged-out token's id. Kept only until the token would have expired anyway; after that
 * the signature check rejects it and the row is cleaned up.
 */
@Getter
@Entity
@Table(name = "revoked_tokens")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RevokedToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String jti;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at", nullable = false)
    private Instant revokedAt;

    public RevokedToken(String jti, Instant expiresAt, Instant revokedAt) {
        this.jti = Objects.requireNonNull(jti);
        this.expiresAt = Objects.requireNonNull(expiresAt);
        this.revokedAt = Objects.requireNonNull(revokedAt);
    }
}
