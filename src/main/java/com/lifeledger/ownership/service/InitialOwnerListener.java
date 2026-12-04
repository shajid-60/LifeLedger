package com.lifeledger.ownership.service;

import com.lifeledger.product.event.ProductRegisteredEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Opens the first ownership-history row when M2 registers a product. A plain (synchronous)
 * listener, so it runs inside the registration transaction: if it fails, nothing is saved.
 */
@Component
class InitialOwnerListener {

    private final OwnershipHistoryService history;

    InitialOwnerListener(OwnershipHistoryService history) {
        this.history = history;
    }

    @EventListener
    void on(ProductRegisteredEvent event) {
        history.recordInitialOwner(event.productId(), event.ownerId(), event.registeredAt());
    }
}
