package com.lifeledger.lookup;

import com.lifeledger.common.exception.ForbiddenException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.AuthenticatedUser;
import com.lifeledger.common.security.CurrentUserProvider;
import org.springframework.stereotype.Component;

/**
 * Who may see a product's full history (service records, ownership history, timeline):
 * the current owner, a holder of an active access grant, or an ADMIN.
 * Same rule as M2's {@code ProductAccessService.canViewHistory}.
 */
@Component
public class HistoryAccessPolicy {

    public static final String ADMIN = "ADMIN";

    private final ProductDirectory products;
    private final CurrentUserProvider currentUser;

    public HistoryAccessPolicy(ProductDirectory products, CurrentUserProvider currentUser) {
        this.products = products;
        this.currentUser = currentUser;
    }

    public boolean canViewHistory(ProductInfo product, AuthenticatedUser user) {
        return user.roles().contains(ADMIN)
                || product.ownerId().equals(user.id())
                || products.hasActiveAccessGrant(product.id(), user.id());
    }

    /**
     * @return the product, if the logged-in user may view its history
     * @throws NotFoundException  if the product does not exist (404)
     * @throws ForbiddenException if the user may not view it (403)
     */
    public ProductInfo requireHistoryAccess(Long productId) {
        ProductInfo product = products.findById(productId)
                .orElseThrow(() -> NotFoundException.of("Product", productId));
        if (!canViewHistory(product, currentUser.currentUser())) {
            throw new ForbiddenException("You may not view the history of this product");
        }
        return product;
    }
}
