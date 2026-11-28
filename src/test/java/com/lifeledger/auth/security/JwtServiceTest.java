package com.lifeledger.auth.security;

import com.lifeledger.auth.security.JwtService.IssuedToken;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-key-0123456789-abcdefghij";
    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");

    private final JwtProperties properties = new JwtProperties(SECRET, Duration.ofHours(1));

    @Test
    void issueThenParse_roundTripsClaims() {
        JwtService jwt = at(NOW);

        IssuedToken issued = jwt.issue(7L, "seller@example.com", Set.of("SELLER", "BUYER"));

        assertThat(issued.expiresAt()).isEqualTo(NOW.plus(Duration.ofHours(1)));
        assertThat(jwt.parse(issued.token())).hasValueSatisfying(claims -> {
            assertThat(claims.jti()).isEqualTo(issued.jti());
            assertThat(claims.userId()).isEqualTo(7L);
            assertThat(claims.email()).isEqualTo("seller@example.com");
            assertThat(claims.roles()).containsExactlyInAnyOrder("SELLER", "BUYER");
            assertThat(claims.expiresAt()).isEqualTo(issued.expiresAt());
        });
    }

    @Test
    void parse_rejectsExpiredToken() {
        String token = at(NOW).issue(7L, "a@example.com", Set.of()).token();

        assertThat(at(NOW.plus(Duration.ofMinutes(59))).parse(token)).isPresent();
        assertThat(at(NOW.plus(Duration.ofMinutes(61))).parse(token)).isEmpty();
    }

    @Test
    void parse_rejectsTokenSignedWithAnotherKey_tamperedOrGarbage() {
        JwtService other = new JwtService(new JwtProperties(SECRET + "-other", Duration.ofHours(1)), fixed(NOW));
        String token = at(NOW).issue(7L, "a@example.com", Set.of("BUYER")).token();
        String[] parts = token.split("\\.");
        String tampered = parts[0] + "." + parts[1].substring(0, parts[1].length() - 2) + "xx." + parts[2];

        assertThat(other.parse(token)).isEmpty();
        assertThat(at(NOW).parse(tampered)).isEmpty();
        assertThat(at(NOW).parse("not-a-jwt")).isEmpty();
        assertThat(at(NOW).parse("")).isEmpty();
    }

    @Test
    void properties_rejectShortSecret_andDefaultExpiryToOneHour() {
        assertThatThrownBy(() -> new JwtProperties("too-short", Duration.ofHours(1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
        assertThatThrownBy(() -> new JwtProperties(null, null)).isInstanceOf(IllegalStateException.class);
        assertThat(new JwtProperties(SECRET, null).expiration()).isEqualTo(Duration.ofHours(1));
    }

    private JwtService at(Instant instant) {
        return new JwtService(properties, fixed(instant));
    }

    private static Clock fixed(Instant instant) {
        return Clock.fixed(instant, ZoneOffset.UTC);
    }
}
