package com.lifeledger.lookup;

import com.lifeledger.passport.service.AccessGrantService;
import com.lifeledger.product.domain.Product;
import com.lifeledger.product.service.ProductService;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * {@link ProductDirectory} backed by M2's services ({@code ProductService.changeOwner},
 * {@code AccessGrantService.revokeAll}), so ownership transfers go through M2's rules.
 */
@Component
class ProductDirectoryAdapter implements ProductDirectory {

    private final ProductService products;
    private final AccessGrantService grants;

    ProductDirectoryAdapter(ProductService products, AccessGrantService grants) {
        this.products = products;
        this.grants = grants;
    }

    @Override
    public Optional<ProductInfo> findById(Long productId) {
        return products.findById(productId).map(ProductDirectoryAdapter::toInfo);
    }

    @Override
    public boolean hasActiveAccessGrant(Long productId, Long userId) {
        return grants.hasActiveGrant(productId, userId);
    }

    @Override
    public void changeOwner(Long productId, Long newOwnerId) {
        products.changeOwner(productId, newOwnerId);
    }

    @Override
    public int revokeAllAccessGrants(Long productId) {
        return grants.revokeAll(productId);
    }

    private static ProductInfo toInfo(Product product) {
        return new ProductInfo(product.getId(), product.getOwnerId(), product.getStatus().name(),
                product.getBrand(), product.getModel(), product.getCreatedAt());
    }
}
