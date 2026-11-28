package com.lifeledger.ownership.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.common.exception.BusinessRuleException;
import com.lifeledger.common.exception.ConflictException;
import com.lifeledger.common.exception.ForbiddenException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.lookup.ProductDirectory;
import com.lifeledger.lookup.ProductInfo;
import com.lifeledger.lookup.UserDirectory;
import com.lifeledger.lookup.UserInfo;
import com.lifeledger.ownership.domain.InvalidStateTransitionException;
import com.lifeledger.ownership.domain.OwnershipTransfer;
import com.lifeledger.ownership.domain.TransferStatus;
import com.lifeledger.ownership.dto.CreateTransferRequest;
import com.lifeledger.ownership.dto.TransferResponse;
import com.lifeledger.ownership.repository.OwnershipTransferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OwnershipTransferServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");
    private static final Long PRODUCT_ID = 5L;
    private static final Long SELLER_ID = 3L;
    private static final Long BUYER_ID = 7L;

    @Mock private OwnershipTransferRepository transfers;
    @Mock private OwnershipHistoryService history;
    @Mock private ProductDirectory products;
    @Mock private UserDirectory users;
    @Mock private CurrentUserProvider currentUser;
    @Mock private ApplicationEventPublisher events;

    private OwnershipTransferService service;

    @BeforeEach
    void setUp() {
        service = new OwnershipTransferService(transfers, history, products, users, currentUser, events,
                Clock.fixed(NOW, ZoneOffset.UTC));
        lenient().when(users.findAllById(anyCollection())).thenReturn(Map.of(
                SELLER_ID, new UserInfo(SELLER_ID, "Seller One", "seller@example.com", true),
                BUYER_ID, new UserInfo(BUYER_ID, "Buyer One", "buyer@example.com", true)));
    }

    @Test
    void initiate_byOwner_createsPendingTransfer() {
        when(currentUser.currentUserId()).thenReturn(SELLER_ID);
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product(SELLER_ID)));
        when(users.findByEmail("buyer@example.com")).thenReturn(Optional.of(buyer(true)));
        when(transfers.saveAndFlush(any(OwnershipTransfer.class))).thenAnswer(inv -> withId(inv.getArgument(0), 42L));

        TransferResponse response = service.initiate(new CreateTransferRequest(PRODUCT_ID, "buyer@example.com"));

        assertThat(response.id()).isEqualTo(42L);
        assertThat(response.status()).isEqualTo(TransferStatus.PENDING);
        assertThat(response.toUser().name()).isEqualTo("Buyer One");
        ArgumentCaptor<AuditableEvent> event = ArgumentCaptor.forClass(AuditableEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().action()).isEqualTo("TRANSFER_INITIATED");
    }

    @Test
    void initiate_byNonOwner_throwsForbidden() {
        when(currentUser.currentUserId()).thenReturn(99L);
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product(SELLER_ID)));

        assertThatThrownBy(() -> service.initiate(new CreateTransferRequest(PRODUCT_ID, "buyer@example.com")))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void initiate_toSelf_throwsBusinessRule() {
        when(currentUser.currentUserId()).thenReturn(SELLER_ID);
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product(SELLER_ID)));
        when(users.findByEmail("seller@example.com"))
                .thenReturn(Optional.of(new UserInfo(SELLER_ID, "Seller One", "seller@example.com", true)));

        assertThatThrownBy(() -> service.initiate(new CreateTransferRequest(PRODUCT_ID, "seller@example.com")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void initiate_unknownRecipient_throwsNotFound() {
        when(currentUser.currentUserId()).thenReturn(SELLER_ID);
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product(SELLER_ID)));
        when(users.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.initiate(new CreateTransferRequest(PRODUCT_ID, "nobody@example.com")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void initiate_whenOpenTransferExists_throwsConflict() {
        when(currentUser.currentUserId()).thenReturn(SELLER_ID);
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product(SELLER_ID)));
        when(users.findByEmail("buyer@example.com")).thenReturn(Optional.of(buyer(true)));
        when(transfers.existsByProductIdAndStatusIn(any(), any())).thenReturn(true);

        assertThatThrownBy(() -> service.initiate(new CreateTransferRequest(PRODUCT_ID, "buyer@example.com")))
                .isInstanceOf(ConflictException.class);
        verify(transfers, never()).saveAndFlush(any());
    }

    @Test
    void initiate_toDisabledUser_throwsBusinessRule() {
        when(currentUser.currentUserId()).thenReturn(SELLER_ID);
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product(SELLER_ID)));
        when(users.findByEmail("buyer@example.com")).thenReturn(Optional.of(buyer(false)));

        assertThatThrownBy(() -> service.initiate(new CreateTransferRequest(PRODUCT_ID, "buyer@example.com")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void accept_bySender_throwsForbidden() {
        when(currentUser.currentUserId()).thenReturn(SELLER_ID);
        when(transfers.findByIdForUpdate(42L)).thenReturn(Optional.of(pendingTransfer()));

        assertThatThrownBy(() -> service.accept(42L)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void complete_whilePending_throwsInvalidStateTransition() {
        when(currentUser.currentUserId()).thenReturn(SELLER_ID);
        when(transfers.findByIdForUpdate(42L)).thenReturn(Optional.of(pendingTransfer()));

        assertThatThrownBy(() -> service.complete(42L))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessage("Cannot complete a transfer in state PENDING");
        verify(products, never()).changeOwner(any(), any());
    }

    @Test
    void complete_whenAccepted_movesOwnershipRevokesGrantsAndGrantsSeller() {
        OwnershipTransfer transfer = pendingTransfer();
        transfer.accept(NOW.minusSeconds(60));
        ProductInfo product = product(SELLER_ID);
        when(currentUser.currentUserId()).thenReturn(SELLER_ID);
        when(transfers.findByIdForUpdate(42L)).thenReturn(Optional.of(transfer));
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product));

        TransferResponse response = service.complete(42L);

        assertThat(response.status()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(response.completedAt()).isEqualTo(NOW);
        InOrder order = inOrder(products, history, users);
        order.verify(products).changeOwner(PRODUCT_ID, BUYER_ID);
        order.verify(products).revokeAllAccessGrants(PRODUCT_ID);
        order.verify(history).transferOwnership(product, SELLER_ID, BUYER_ID, NOW);
        order.verify(users).grantRole(BUYER_ID, "SELLER");
    }

    @Test
    void complete_whenSenderNoLongerOwns_throwsConflict() {
        OwnershipTransfer transfer = pendingTransfer();
        transfer.accept(NOW);
        when(currentUser.currentUserId()).thenReturn(SELLER_ID);
        when(transfers.findByIdForUpdate(42L)).thenReturn(Optional.of(transfer));
        when(products.findById(PRODUCT_ID)).thenReturn(Optional.of(product(123L)));

        assertThatThrownBy(() -> service.complete(42L)).isInstanceOf(ConflictException.class);
        verify(products, never()).changeOwner(any(), any());
    }

    private static ProductInfo product(Long ownerId) {
        return new ProductInfo(PRODUCT_ID, ownerId, "ACTIVE", "Dell", "XPS 13", NOW.minusSeconds(86_400 * 300L));
    }

    private static UserInfo buyer(boolean enabled) {
        return new UserInfo(BUYER_ID, "Buyer One", "buyer@example.com", enabled);
    }

    private static OwnershipTransfer pendingTransfer() {
        return withId(new OwnershipTransfer(PRODUCT_ID, SELLER_ID, BUYER_ID), 42L);
    }

    private static OwnershipTransfer withId(OwnershipTransfer transfer, Long id) {
        ReflectionTestUtils.setField(transfer, "id", id);
        return transfer;
    }
}
