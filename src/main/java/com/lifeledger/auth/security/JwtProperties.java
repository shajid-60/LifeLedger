package com.lifeledger.auth.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * {@code lifeledger.jwt.*}: the HMAC signing secret (env {@code JWT_SECRET}) and how long an
 * access token lives (env {@code JWT_EXPIRATION}, ISO-8601, default 1 hour).
 */
@ConfigurationProperties(prefix = "lifeledger.jwt")
public record JwtProperties(String secret, Duration expiration) {

    /** HS256 needs a key of at least 256 bits. */
    public static final int MIN_SECRET_BYTES = 32;

    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("lifeledger.jwt.secret (env JWT_SECRET) must be at least "
                    + MIN_SECRET_BYTES + " characters; see .env.example");
        }
        if (expiration == null) {
            expiration = Duration.ofHours(1);
        }
        if (expiration.isNegative() || expiration.isZero()) {
            throw new IllegalStateException("lifeledger.jwt.expiration must be positive");
        }
    }
}
