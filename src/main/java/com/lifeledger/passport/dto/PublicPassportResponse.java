package com.lifeledger.passport.dto;

import com.lifeledger.product.domain.ProductStatus;
import com.lifeledger.product.dto.CategoryResponse;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * What anyone who scans the QR sees: enough to judge the device, nothing personal.
 * Deliberately no serial number, owner, repair-shop names, costs or descriptions.
 *
 * @param productId            the product's id, so an approved repair shop that scanned the QR code can add a
 *                             service record ({@code POST /products/{productId}/service-records}); every other
 *                             product endpoint still checks ownership or an access grant
 * @param verifiedServiceCount number of service records that are not voided
 * @param serviceDates         dates of those records, newest first
 */
public record PublicPassportResponse(
        Long productId,
        String publicCode,
        String brand,
        String model,
        CategoryResponse category,
        ProductStatus status,
        Instant registeredAt,
        long verifiedServiceCount,
        List<LocalDate> serviceDates,
        LocalDate lastServiceDate,
        boolean underWarranty,
        List<PassportLabel> labels) {
}
