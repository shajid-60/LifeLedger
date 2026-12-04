package com.lifeledger.passport.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductAccessGrantTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");

    @Test
    void status_isActiveUntilExpiry_thenExpired() {
        ProductAccessGrant grant = new ProductAccessGrant(1L, 2L, NOW.plusSeconds(60));

        assertThat(grant.statusAt(NOW)).isEqualTo(GrantStatus.ACTIVE);
        assertThat(grant.isActiveAt(NOW.plusSeconds(60))).isFalse();
        assertThat(grant.statusAt(NOW.plusSeconds(61))).isEqualTo(GrantStatus.EXPIRED);
    }

    @Test
    void revoke_winsOverExpiry_andCannotHappenTwice() {
        ProductAccessGrant grant = new ProductAccessGrant(1L, 2L, NOW.plusSeconds(60));

        grant.revoke(NOW);

        assertThat(grant.statusAt(NOW)).isEqualTo(GrantStatus.REVOKED);
        assertThat(grant.getRevokedAt()).isEqualTo(NOW);
        assertThatThrownBy(() -> grant.revoke(NOW)).isInstanceOf(IllegalStateException.class);
    }
}
