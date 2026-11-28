package com.lifeledger.product.dto;

import com.lifeledger.product.domain.ProductCategory;

public record CategoryResponse(Long id, String code, String name) {

    public static CategoryResponse of(ProductCategory category) {
        return new CategoryResponse(category.getId(), category.getCode(), category.getName());
    }
}
