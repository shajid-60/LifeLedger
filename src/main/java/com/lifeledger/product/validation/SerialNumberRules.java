package com.lifeledger.product.validation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Shared building blocks for the category strategies, configured per category: serial length,
 * whether a digit is required, and the earliest accepted purchase date.
 */
final class SerialNumberRules {

    /** Letters, digits and dashes; starts and ends with a letter or digit. */
    private static final Pattern ALPHABET = Pattern.compile("^[A-Z0-9](?:[A-Z0-9-]*[A-Z0-9])?$");
    private static final Pattern HAS_DIGIT = Pattern.compile(".*\\d.*");

    private final String categoryName;
    private final int minLength;
    private final int maxLength;
    private final boolean digitRequired;
    private final LocalDate earliestPurchase;

    SerialNumberRules(String categoryName, int minLength, int maxLength, boolean digitRequired,
                      LocalDate earliestPurchase) {
        this.categoryName = categoryName;
        this.minLength = minLength;
        this.maxLength = maxLength;
        this.digitRequired = digitRequired;
        this.earliestPurchase = earliestPurchase;
    }

    List<String> check(ProductDraft product) {
        List<String> problems = new ArrayList<>();
        String serial = product.serialNumber();
        if (serial.length() < minLength || serial.length() > maxLength) {
            problems.add("%s serial number must be %d-%d characters long"
                    .formatted(categoryName, minLength, maxLength));
        }
        if (!ALPHABET.matcher(serial).matches()) {
            problems.add(categoryName + " serial number may contain only letters, digits and inner dashes");
        }
        if (digitRequired && !HAS_DIGIT.matcher(serial).matches()) {
            problems.add(categoryName + " serial number must contain at least one digit");
        }
        if (product.purchaseDate() != null && product.purchaseDate().isBefore(earliestPurchase)) {
            problems.add("%s purchase date cannot be before %s".formatted(categoryName, earliestPurchase));
        }
        return problems;
    }
}
