package com.lifeledger.product.dto;

import com.lifeledger.product.domain.Product;
import com.lifeledger.product.domain.ProductStatus;

import java.time.Instant;
import java.time.LocalDate;

/** A product as its owner (or an ADMIN) sees it, serial number included. */
public record ProductResponse(
        Long id,
        String publicCode,
        CategoryResponse category,
        String serialNumber,
        String brand,
        String model,
        LocalDate purchaseDate,
        ProductStatus status,
        Long ownerId,
        Instant createdAt,
        Instant updatedAt) {

    public static ProductResponse of(Product product) {
        return new ProductResponse(product.getId(), product.getPublicCode(), CategoryResponse.of(product.getCategory()),
                product.getSerialNumber(), product.getBrand(), product.getModel(), product.getPurchaseDate(),
                product.getStatus(), product.getOwnerId(), product.getCreatedAt(), product.getUpdatedAt());
    }
}
