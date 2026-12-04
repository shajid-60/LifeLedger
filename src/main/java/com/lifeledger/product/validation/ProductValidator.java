package com.lifeledger.product.validation;

import com.lifeledger.common.exception.BusinessRuleException;
import com.lifeledger.product.domain.ProductCategory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Context of the Strategy pattern: looks up the strategy bean named by the category and runs it.
 * Spring injects every {@link ProductValidationStrategy} keyed by bean name.
 */
@Component
public class ProductValidator {

    private final Map<String, ProductValidationStrategy> strategies;

    public ProductValidator(Map<String, ProductValidationStrategy> strategies) {
        this.strategies = Map.copyOf(strategies);
    }

    /**
     * @throws BusinessRuleException (400) listing every problem, if the product breaks a category rule
     * @throws IllegalStateException if the category names a strategy bean that does not exist
     */
    public void validate(ProductCategory category, ProductDraft product) {
        ProductValidationStrategy strategy = strategies.get(category.getValidationStrategy());
        if (strategy == null) {
            throw new IllegalStateException("No validation strategy bean '%s' for category %s"
                    .formatted(category.getValidationStrategy(), category.getCode()));
        }
        List<String> problems = strategy.validate(product);
        if (!problems.isEmpty()) {
            throw new BusinessRuleException(String.join("; ", problems));
        }
    }
}
