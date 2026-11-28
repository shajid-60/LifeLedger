package com.lifeledger.product.validation;

import java.util.List;

/**
 * Strategy pattern: category-specific rules for a product's details. Each implementation is a
 * Spring bean whose name is stored in {@code product_categories.validation_strategy}, and
 * {@link ProductValidator} picks the bean for the product's category at runtime.
 *
 * <p>Generic checks (required fields, lengths, purchase date not in the future) are done by
 * Bean Validation on the request; strategies only add what differs per category.
 */
public interface ProductValidationStrategy {

    /**
     * @return human-readable problems, empty if the product is valid for this category
     */
    List<String> validate(ProductDraft product);
}
