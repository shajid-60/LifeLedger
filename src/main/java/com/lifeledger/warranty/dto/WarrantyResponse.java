package com.lifeledger.warranty.dto;

import com.lifeledger.warranty.domain.Warranty;

import java.time.Instant;
import java.time.LocalDate;

/**
 * @param active true if today (UTC) is inside the warranty period
 */
public record WarrantyResponse(
        Long id,
        Long productId,
        String provider,
        LocalDate startDate,
        LocalDate endDate,
        String terms,
        boolean active,
        Instant createdAt) {

    public static WarrantyResponse of(Warranty warranty, LocalDate today) {
        return new WarrantyResponse(warranty.getId(), warranty.getProductId(), warranty.getProvider(),
                warranty.getStartDate(), warranty.getEndDate(), warranty.getTerms(), warranty.isActiveOn(today),
                warranty.getCreatedAt());
    }
}
