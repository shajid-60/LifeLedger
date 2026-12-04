package com.lifeledger.ownership.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Instant;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The whole transfer state machine: every (state, action) pair is either a legal move to the
 * expected state or an {@link InvalidStateTransitionException}.
 */
class OwnershipTransferStateTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");

    /** Legal transitions only; every other pair must throw. */
    private static final Map<TransferStatus, Map<TransferAction, TransferStatus>> LEGAL = Map.of(
            TransferStatus.PENDING, Map.of(
                    TransferAction.ACCEPT, TransferStatus.ACCEPTED,
                    TransferAction.REJECT, TransferStatus.REJECTED,
                    TransferAction.CANCEL, TransferStatus.CANCELLED),
            TransferStatus.ACCEPTED, Map.of(
                    TransferAction.CANCEL, TransferStatus.CANCELLED,
                    TransferAction.COMPLETE, TransferStatus.COMPLETED),
            TransferStatus.COMPLETED, Map.of(),
            TransferStatus.REJECTED, Map.of(),
            TransferStatus.CANCELLED, Map.of());

    static Stream<Arguments> everyStateAndAction() {
        return Stream.of(TransferStatus.values())
                .flatMap(status -> Stream.of(TransferAction.values()).map(action -> Arguments.of(status, action)));
    }

    @ParameterizedTest(name = "{0} --{1}-->")
    @MethodSource("everyStateAndAction")
    void transitionTable(TransferStatus from, TransferAction action) {
        OwnershipTransfer transfer = transferIn(from);
        TransferStatus expected = LEGAL.get(from).get(action);

        if (expected != null) {
            perform(transfer, action);
            assertThat(transfer.getStatus()).isEqualTo(expected);
        } else {
            assertThatThrownBy(() -> perform(transfer, action))
                    .isInstanceOf(InvalidStateTransitionException.class)
                    .hasMessage("Cannot " + action.verb() + " a transfer in state " + from);
            assertThat(transfer.getStatus()).isEqualTo(from);
        }
    }

    @Test
    void newTransfer_isPending_andOpen() {
        OwnershipTransfer transfer = new OwnershipTransfer(5L, 3L, 7L);

        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.PENDING);
        assertThat(transfer.getStatus().isOpen()).isTrue();
        assertThat(transfer.state()).isInstanceOf(PendingState.class);
    }

    @Test
    void transferToSelf_isRejected() {
        assertThatThrownBy(() -> new OwnershipTransfer(5L, 3L, 3L)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void acceptThenComplete_setsTimestamps() {
        OwnershipTransfer transfer = new OwnershipTransfer(5L, 3L, 7L);
        Instant later = NOW.plusSeconds(3600);

        transfer.accept(NOW);
        transfer.complete(later);

        assertThat(transfer.getAcceptedAt()).isEqualTo(NOW);
        assertThat(transfer.getCompletedAt()).isEqualTo(later);
        assertThat(transfer.getClosedAt()).isEqualTo(later);
        assertThat(transfer.getStatus().isOpen()).isFalse();
    }

    @Test
    void reject_closesWithoutCompletion() {
        OwnershipTransfer transfer = new OwnershipTransfer(5L, 3L, 7L);

        transfer.reject(NOW);

        assertThat(transfer.getClosedAt()).isEqualTo(NOW);
        assertThat(transfer.getCompletedAt()).isNull();
    }

    private static OwnershipTransfer transferIn(TransferStatus status) {
        OwnershipTransfer transfer = new OwnershipTransfer(5L, 3L, 7L);
        switch (status) {
            case PENDING -> { }
            case ACCEPTED -> transfer.accept(NOW);
            case COMPLETED -> {
                transfer.accept(NOW);
                transfer.complete(NOW);
            }
            case REJECTED -> transfer.reject(NOW);
            case CANCELLED -> transfer.cancel(NOW);
        }
        return transfer;
    }

    private static void perform(OwnershipTransfer transfer, TransferAction action) {
        switch (action) {
            case ACCEPT -> transfer.accept(NOW);
            case REJECT -> transfer.reject(NOW);
            case CANCEL -> transfer.cancel(NOW);
            case COMPLETE -> transfer.complete(NOW);
        }
    }
}
