package com.lifeledger.passport;

/**
 * Cross-module contract (M2 → M3): may this user see the product's full history?
 * True for the current owner and for a holder of an active (not revoked, not expired) access
 * grant. ADMIN is not decided here; callers check the role themselves.
 */
public interface ProductAccessService {

    boolean canViewHistory(Long productId, Long userId);
}
