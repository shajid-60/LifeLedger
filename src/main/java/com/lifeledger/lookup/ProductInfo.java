package com.lifeledger.lookup;

import java.time.Instant;

/**
 * The product facts M3 needs.
 *
 * @param status ACTIVE or ARCHIVED
 */
public record ProductInfo(Long id, Long ownerId, String status, String brand, String model, Instant createdAt) {

    public boolean isActive() {
        return "ACTIVE".equals(status);
    }
}
