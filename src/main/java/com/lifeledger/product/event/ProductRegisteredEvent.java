package com.lifeledger.product.event;

import java.time.Instant;

/**
 * Published (synchronously, inside the registration transaction) when a product is created.
 * M3's ownership module listens and opens the first ownership-history row, so M2 does not
 * depend on M3's services.
 */
public record ProductRegisteredEvent(Long productId, Long ownerId, Instant registeredAt) {
}
