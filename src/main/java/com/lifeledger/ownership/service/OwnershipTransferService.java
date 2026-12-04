package com.lifeledger.ownership.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.common.exception.BusinessRuleException;
import com.lifeledger.common.exception.ConflictException;
import com.lifeledger.common.exception.ForbiddenException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.lookup.HistoryAccessPolicy;
import com.lifeledger.lookup.ProductDirectory;
import com.lifeledger.lookup.ProductInfo;
import com.lifeledger.lookup.UserDirectory;
import com.lifeledger.lookup.UserInfo;
import com.lifeledger.ownership.domain.OwnershipTransfer;
import com.lifeledger.ownership.domain.TransferAction;
import com.lifeledger.ownership.domain.TransferStatus;
import com.lifeledger.ownership.dto.CreateTransferRequest;
import com.lifeledger.ownership.dto.TransferDirection;
import com.lifeledger.ownership.dto.TransferResponse;
import com.lifeledger.ownership.repository.OwnershipTransferRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static com.lifeledger.ownership.service.OwnershipHistoryService.userRef;

/**
 * Ownership transfers. Who may act is checked here (sender vs recipient); whether the action is
 * allowed in the current status is decided by the transfer's {@code TransferState}.
 *
 * <p>Completing a transfer is one transaction: the product's owner changes, every access grant is
 * revoked, ownership history is closed and reopened, and the recipient gets the SELLER role so
 * they can sell it on.
 */
@Service
@Transactional(readOnly = true)
public class OwnershipTransferService {

    static final String ENTITY = "OwnershipTransfer";
    static final String SELLER = "SELLER";
    private static final Set<TransferStatus> OPEN = EnumSet.of(TransferStatus.PENDING, TransferStatus.ACCEPTED);

    private final OwnershipTransferRepository transfers;
    private final OwnershipHistoryService history;
    private final ProductDirectory products;
    private final UserDirectory users;
    private final CurrentUserProvider currentUser;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public OwnershipTransferService(OwnershipTransferRepository transfers, OwnershipHistoryService history,
                                    ProductDirectory products, UserDirectory users, CurrentUserProvider currentUser,
                                    ApplicationEventPublisher events, Clock clock) {
        this.transfers = transfers;
        this.history = history;
        this.products = products;
        this.users = users;
        this.currentUser = currentUser;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public TransferResponse initiate(CreateTransferRequest request) {
        Long me = currentUser.currentUserId();
        ProductInfo product = products.findById(request.productId())
                .orElseThrow(() -> NotFoundException.of("Product", request.productId()));
        if (!product.ownerId().equals(me)) {
            throw new ForbiddenException("Only the current owner can transfer this product");
        }
        if (!product.isActive()) {
            throw new ConflictException("Product " + product.id() + " is archived and cannot be transferred");
        }
        UserInfo recipient = users.findByEmail(request.recipientEmail())
                .orElseThrow(() -> new NotFoundException("No user with email " + request.recipientEmail().trim()));
        if (recipient.id().equals(me)) {
            throw new BusinessRuleException("You cannot transfer a product to yourself");
        }
        if (!recipient.enabled()) {
            throw new BusinessRuleException("The recipient's account is disabled");
        }
        if (transfers.existsByProductIdAndStatusIn(product.id(), OPEN)) {
            throw new ConflictException("Product " + product.id() + " already has an open transfer");
        }

        OwnershipTransfer transfer = transfers.saveAndFlush(new OwnershipTransfer(product.id(), me, recipient.id()));
        publish(me, "TRANSFER_INITIATED", transfer);
        return toResponse(transfer);
    }

    /** The logged-in user's transfers; {@code direction == null} means sent and received. */
    public Page<TransferResponse> list(TransferDirection direction, Pageable pageable) {
        Long me = currentUser.currentUserId();
        Page<OwnershipTransfer> page;
        if (direction == null) {
            page = transfers.findInvolving(me, pageable);
        } else {
            page = switch (direction) {
                case INCOMING -> transfers.findByToUserId(me, pageable);
                case OUTGOING -> transfers.findByFromUserId(me, pageable);
            };
        }
        Set<Long> ids = new HashSet<>();
        page.forEach(t -> {
            ids.add(t.getFromUserId());
            ids.add(t.getToUserId());
        });
        Map<Long, UserInfo> names = users.findAllById(ids);
        return page.map(t -> toResponse(t, names));
    }

    /** One transfer; sender, recipient or ADMIN only. */
    public TransferResponse get(Long id) {
        OwnershipTransfer transfer = transfers.findById(id).orElseThrow(() -> NotFoundException.of("Transfer", id));
        Long me = currentUser.currentUserId();
        if (!transfer.isSender(me) && !transfer.isRecipient(me) && !currentUser.hasRole(HistoryAccessPolicy.ADMIN)) {
            throw new ForbiddenException("You are not part of this transfer");
        }
        return toResponse(transfer);
    }

    @Transactional
    public TransferResponse accept(Long id) {
        return act(id, TransferAction.ACCEPT);
    }

    @Transactional
    public TransferResponse reject(Long id) {
        return act(id, TransferAction.REJECT);
    }

    @Transactional
    public TransferResponse cancel(Long id) {
        return act(id, TransferAction.CANCEL);
    }

    @Transactional
    public TransferResponse complete(Long id) {
        return act(id, TransferAction.COMPLETE);
    }

    private TransferResponse act(Long id, TransferAction action) {
        Long me = currentUser.currentUserId();
        OwnershipTransfer transfer = transfers.findByIdForUpdate(id)
                .orElseThrow(() -> NotFoundException.of("Transfer", id));
        requireActor(transfer, action, me);
        Instant now = clock.instant();

        switch (action) {
            case ACCEPT -> transfer.accept(now);
            case REJECT -> transfer.reject(now);
            case CANCEL -> transfer.cancel(now);
            case COMPLETE -> completeHandOver(transfer, now);
        }
        transfers.flush();

        publish(me, "TRANSFER_" + pastTense(action), transfer);
        return toResponse(transfer);
    }

    private void completeHandOver(OwnershipTransfer transfer, Instant now) {
        transfer.complete(now); // throws 409 unless ACCEPTED
        ProductInfo product = products.findById(transfer.getProductId())
                .orElseThrow(() -> NotFoundException.of("Product", transfer.getProductId()));
        if (!product.ownerId().equals(transfer.getFromUserId())) {
            throw new ConflictException("The sender no longer owns product " + product.id());
        }
        products.changeOwner(product.id(), transfer.getToUserId());
        products.revokeAllAccessGrants(product.id());
        history.transferOwnership(product, transfer.getFromUserId(), transfer.getToUserId(), now);
        users.grantRole(transfer.getToUserId(), SELLER);
    }

    private static void requireActor(OwnershipTransfer transfer, TransferAction action, Long me) {
        boolean allowed = switch (action) {
            case ACCEPT, REJECT -> transfer.isRecipient(me);
            case CANCEL, COMPLETE -> transfer.isSender(me);
        };
        if (!allowed) {
            String who = (action == TransferAction.ACCEPT || action == TransferAction.REJECT) ? "recipient" : "sender";
            throw new ForbiddenException("Only the " + who + " can " + action.verb() + " this transfer");
        }
    }

    private static String pastTense(TransferAction action) {
        return switch (action) {
            case ACCEPT -> "ACCEPTED";
            case REJECT -> "REJECTED";
            case CANCEL -> "CANCELLED";
            case COMPLETE -> "COMPLETED";
        };
    }

    private void publish(Long actorId, String auditAction, OwnershipTransfer transfer) {
        events.publishEvent(AuditableEvent.of(actorId, auditAction, ENTITY, transfer.getId(), Map.of(
                "productId", transfer.getProductId(),
                "fromUserId", transfer.getFromUserId(),
                "toUserId", transfer.getToUserId(),
                "status", transfer.getStatus().name())));
    }

    private TransferResponse toResponse(OwnershipTransfer transfer) {
        return toResponse(transfer, users.findAllById(Set.of(transfer.getFromUserId(), transfer.getToUserId())));
    }

    private static TransferResponse toResponse(OwnershipTransfer t, Map<Long, UserInfo> names) {
        return new TransferResponse(t.getId(), t.getProductId(),
                userRef(names, t.getFromUserId()), userRef(names, t.getToUserId()),
                t.getStatus(), t.getCreatedAt(), t.getAcceptedAt(), t.getCompletedAt(), t.getClosedAt());
    }
}
