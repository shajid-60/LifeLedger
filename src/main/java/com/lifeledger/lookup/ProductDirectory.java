package com.lifeledger.lookup;

import java.util.Optional;

/**
 * Product questions and the owner change done when a transfer completes (M2's tables).
 */
public interface ProductDirectory {

    Optional<ProductInfo> findById(Long productId);

    /** True if the user holds a grant for the product that is neither revoked nor expired. */
    boolean hasActiveAccessGrant(Long productId, Long userId);

    /** Sets products.owner_id. Replace with {@code ProductService.changeOwner} once M2 merges it. */
    void changeOwner(Long productId, Long newOwnerId);

    /** Revokes every open access grant. Replace with {@code AccessGrantService.revokeAll}. */
    int revokeAllAccessGrants(Long productId);
}
