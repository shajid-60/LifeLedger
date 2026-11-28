package com.lifeledger.lookup;

import java.util.Optional;

/**
 * Product questions and the owner change done when a transfer completes. Implemented by
 * {@link ProductDirectoryAdapter} on top of M2's services.
 */
public interface ProductDirectory {

    Optional<ProductInfo> findById(Long productId);

    /** True if the user holds a grant for the product that is neither revoked nor expired. */
    boolean hasActiveAccessGrant(Long productId, Long userId);

    /** Sets the product's owner ({@code ProductService.changeOwner}). */
    void changeOwner(Long productId, Long newOwnerId);

    /** Revokes every open access grant ({@code AccessGrantService.revokeAll}). */
    int revokeAllAccessGrants(Long productId);
}
