package com.lifeledger.auth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Issues and verifies HMAC-SHA access tokens (HS256, HS384 or HS512, chosen by jjwt from the
 * secret length). A token carries the user id (subject), email and
 * roles, plus a random {@code jti} so a single token can be revoked at logout.
 */
@Service
public class JwtService {

    static final String EMAIL = "email";
    static final String ROLES = "roles";

    private final SecretKey key;
    private final JwtProperties properties;
    private final Clock clock;

    public JwtService(JwtProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.key = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
    }

    public IssuedToken issue(Long userId, String email, Set<String> roles) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.expiration());
        String jti = UUID.randomUUID().toString();
        String token = Jwts.builder()
                .id(jti)
                .subject(userId.toString())
                .claim(EMAIL, email)
                .claim(ROLES, roles.stream().sorted().toList())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(key)
                .compact();
        return new IssuedToken(token, jti, expiresAt);
    }

    /**
     * @return the token's claims, or empty if the signature is wrong, it has expired or it is
     *         malformed (the caller treats the request as anonymous)
     */
    public Optional<TokenClaims> parse(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            List<?> roles = claims.get(ROLES, List.class);
            return Optional.of(new TokenClaims(
                    claims.getId(),
                    Long.valueOf(claims.getSubject()),
                    claims.get(EMAIL, String.class),
                    roles == null ? Set.of() : Set.copyOf(roles.stream().map(String::valueOf).toList()),
                    claims.getExpiration().toInstant()));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public record IssuedToken(String token, String jti, Instant expiresAt) {
    }

    public record TokenClaims(String jti, Long userId, String email, Set<String> roles, Instant expiresAt) {
    }
}
