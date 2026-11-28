package com.lifeledger.product.validation;

import java.time.LocalDate;

/**
 * The product details a {@link ProductValidationStrategy} checks, already trimmed; the serial
 * number is upper-case.
 */
public record ProductDraft(String serialNumber, String brand, String model, LocalDate purchaseDate) {
}
