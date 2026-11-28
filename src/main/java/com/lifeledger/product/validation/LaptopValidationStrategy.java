package com.lifeledger.product.validation;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * Laptops: manufacturer serials (service tags) are 7-20 characters and always contain a digit;
 * laptops bought before 2000 are out of scope.
 */
@Component(LaptopValidationStrategy.BEAN_NAME)
public class LaptopValidationStrategy implements ProductValidationStrategy {

    public static final String BEAN_NAME = "laptopValidationStrategy";

    private static final SerialNumberRules RULES =
            new SerialNumberRules("Laptop", 7, 20, true, LocalDate.of(2000, 1, 1));

    @Override
    public List<String> validate(ProductDraft product) {
        return RULES.check(product);
    }
}
