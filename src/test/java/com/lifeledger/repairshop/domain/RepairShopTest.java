package com.lifeledger.repairshop.domain;

import com.lifeledger.common.exception.ConflictException;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RepairShopTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");

    @Test
    void approve_fromPending_thenSuspend_thenReinstate() {
        RepairShop shop = new RepairShop(1L, "FixIt", "Khulna", "LIC-1");

        shop.approve(9L, NOW);
        assertThat(shop.isApproved()).isTrue();
        assertThat(shop.getApprovedBy()).isEqualTo(9L);
        assertThat(shop.getApprovedAt()).isEqualTo(NOW);

        shop.suspend();
        assertThat(shop.getStatus()).isEqualTo(RepairShopStatus.SUSPENDED);

        shop.approve(9L, NOW.plusSeconds(60));
        assertThat(shop.isApproved()).isTrue();
    }

    @Test
    void reject_thenReapply_returnsToPending() {
        RepairShop shop = new RepairShop(1L, "FixIt", "Khulna", "LIC-1");

        shop.reject();
        shop.reapply("FixIt 2", "Dhaka", "LIC-2");

        assertThat(shop.getStatus()).isEqualTo(RepairShopStatus.PENDING);
        assertThat(shop.getLicenceNo()).isEqualTo("LIC-2");
    }

    @Test
    void invalidTransitions_are409() {
        RepairShop pending = new RepairShop(1L, "FixIt", "Khulna", "LIC-1");
        assertThatThrownBy(pending::suspend).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> pending.reapply("a", "b", "c")).isInstanceOf(ConflictException.class);

        pending.reject();
        assertThatThrownBy(() -> pending.approve(9L, NOW)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(pending::reject).isInstanceOf(ConflictException.class);

        RepairShop approved = new RepairShop(2L, "Fix", "Khulna", "LIC-3");
        approved.approve(9L, NOW);
        assertThatThrownBy(() -> approved.approve(9L, NOW)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(approved::reject).isInstanceOf(ConflictException.class);
    }
}
