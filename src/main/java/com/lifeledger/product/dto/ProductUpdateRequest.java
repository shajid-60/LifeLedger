package com.lifeledger.product.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Body of {@code PUT /products/{id}}. The category and public code cannot change; the new
 * details are re-checked by the product's category strategy.
 */
public record ProductUpdateRequest(
        @NotBlank @Size(max = 100) String serialNumber,
        @NotBlank @Size(max = 100) String brand,
        @NotBlank @Size(max = 100) String model,
        @PastOrPresent LocalDate purchaseDate) {
}
