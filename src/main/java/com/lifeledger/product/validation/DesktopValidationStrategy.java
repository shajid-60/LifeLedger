package com.lifeledger.product.validation;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Desktops: serials are 5-30 characters. Self-built machines (brand "Custom") have no factory
 * serial, so the shop-assigned serial must start with {@code CB-} to make that visible; other
 * brands need a digit like laptops. Desktops bought before 1990 are out of scope.
 */
@Component(DesktopValidationStrategy.BEAN_NAME)
public class DesktopValidationStrategy implements ProductValidationStrategy {

    public static final String BEAN_NAME = "desktopValidationStrategy";
    static final String CUSTOM_BRAND = "Custom";
    static final String CUSTOM_PREFIX = "CB-";

    private static final LocalDate EARLIEST = LocalDate.of(1990, 1, 1);
    private static final SerialNumberRules BRANDED = new SerialNumberRules("Desktop", 5, 30, true, EARLIEST);
    private static final SerialNumberRules CUSTOM = new SerialNumberRules("Desktop", 5, 30, false, EARLIEST);

    @Override
    public List<String> validate(ProductDraft product) {
        if (!CUSTOM_BRAND.equalsIgnoreCase(product.brand())) {
            return BRANDED.check(product);
        }
        List<String> problems = new ArrayList<>(CUSTOM.check(product));
        if (!product.serialNumber().startsWith(CUSTOM_PREFIX)) {
            problems.add("Custom-built desktop serial number must start with " + CUSTOM_PREFIX);
        }
        return problems;
    }
}
