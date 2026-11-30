package com.lifeledger.ownership.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Singleton pattern: one shared, stateless instance per transfer state. */
class TransferStateSingletonTest {

    @ParameterizedTest
    @EnumSource(TransferStatus.class)
    void eachStatus_alwaysReturnsTheSameInstance_matchingItsStatus(TransferStatus status) {
        TransferState first = status.state();

        assertThat(status.state()).isSameAs(first);
        assertThat(first.status()).isEqualTo(status);
    }

    @ParameterizedTest
    @EnumSource(TransferStatus.class)
    void stateClasses_cannotBeInstantiatedFromOutside(TransferStatus status) {
        Constructor<?>[] constructors = status.state().getClass().getDeclaredConstructors();

        assertThat(constructors).allSatisfy(c -> assertThat(Modifier.isPrivate(c.getModifiers())).isTrue());
        assertThat(Modifier.isFinal(status.state().getClass().getModifiers())).isTrue();
    }

    @Test
    void transfersShareStateObjects() {
        OwnershipTransfer first = new OwnershipTransfer(1L, 2L, 3L);
        OwnershipTransfer second = new OwnershipTransfer(4L, 5L, 6L);

        assertThat(first.state()).isSameAs(second.state()).isSameAs(PendingState.INSTANCE);
    }

    @Test
    void fiveStatuses_fiveDistinctInstances() {
        Map<TransferState, Boolean> distinct = new IdentityHashMap<>();
        Arrays.stream(TransferStatus.values()).forEach(s -> distinct.put(s.state(), true));

        assertThat(distinct).hasSize(TransferStatus.values().length);
    }
}
