package com.lifeledger.ownership.service;

import com.lifeledger.lookup.HistoryAccessPolicy;
import com.lifeledger.lookup.ProductInfo;
import com.lifeledger.lookup.UserDirectory;
import com.lifeledger.lookup.UserInfo;
import com.lifeledger.ownership.domain.OwnershipHistory;
import com.lifeledger.ownership.dto.OwnershipHistoryResponse;
import com.lifeledger.ownership.dto.UserRef;
import com.lifeledger.ownership.repository.OwnershipHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Keeps ownership_history in step with ownership: exactly one open row (the current owner) per
 * product, closed and replaced when a transfer completes.
 */
@Service
@Transactional(readOnly = true)
public class OwnershipHistoryService {

    private final OwnershipHistoryRepository history;
    private final HistoryAccessPolicy access;
    private final UserDirectory users;

    public OwnershipHistoryService(OwnershipHistoryRepository history, HistoryAccessPolicy access, UserDirectory users) {
        this.history = history;
        this.access = access;
        this.users = users;
    }

    /**
     * Opens the first owner's row. M2 calls this when a product is registered; it does nothing if
     * the product already has a current owner row.
     */
    @Transactional
    public void recordInitialOwner(Long productId, Long ownerId, Instant since) {
        if (history.findByProductIdAndOwnedToIsNull(productId).isEmpty()) {
            history.save(new OwnershipHistory(productId, ownerId, since));
        }
    }

    /**
     * Closes the current owner's row and opens the new owner's row at {@code when}. Must run inside
     * the transfer-completion transaction. If the product never got an initial row (registered
     * before history existed), the previous owner's period is back-filled from the product's
     * creation time.
     */
    @Transactional
    public void transferOwnership(ProductInfo product, Long fromUserId, Long toUserId, Instant when) {
        OwnershipHistory previous = history.findByProductIdAndOwnedToIsNull(product.id())
                .orElseGet(() -> new OwnershipHistory(product.id(), fromUserId, product.createdAt()));
        previous.close(when);
        // Flush the close before inserting the new open row: the partial unique index allows
        // only one row with owned_to IS NULL per product, and Hibernate would insert first.
        history.saveAndFlush(previous);
        history.save(new OwnershipHistory(product.id(), toUserId, when));
    }

    /** Owners of the product, current first; owner, share holder or ADMIN only. */
    public List<OwnershipHistoryResponse> historyFor(Long productId) {
        ProductInfo product = access.requireHistoryAccess(productId);
        List<OwnershipHistory> rows = history.findByProductIdOrderByOwnedFromDesc(productId);
        if (rows.isEmpty()) {
            // Product registered without a history row: its owner has owned it since creation.
            rows = List.of(new OwnershipHistory(productId, product.ownerId(), product.createdAt()));
        }
        Map<Long, UserInfo> owners = users.findAllById(
                rows.stream().map(OwnershipHistory::getOwnerId).collect(Collectors.toSet()));
        return rows.stream()
                .map(row -> new OwnershipHistoryResponse(userRef(owners, row.getOwnerId()),
                        row.getOwnedFrom(), row.getOwnedTo()))
                .toList();
    }

    static UserRef userRef(Map<Long, UserInfo> users, Long id) {
        UserInfo user = users.get(id);
        return new UserRef(id, user == null ? null : user.name());
    }
}
