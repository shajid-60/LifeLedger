package com.lifeledger.product.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Body of {@code POST /products}. Category-specific rules (serial format, earliest purchase
 * date) are checked afterwards by the category's validation strategy.
 *
 * @param categoryCode LAPTOP or DESKTOP
 */
public record ProductRequest(
        @NotBlank @Size(max = 30) String categoryCode,
        @NotBlank @Size(max = 100) String serialNumber,
        @NotBlank @Size(max = 100) String brand,
        @NotBlank @Size(max = 100) String model,
        @PastOrPresent LocalDate purchaseDate) {
}
