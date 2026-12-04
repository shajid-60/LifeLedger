package com.lifeledger.warranty.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Body of {@code POST} and {@code PUT /products/{id}/warranties}. */
public record WarrantyRequest(
        @NotBlank @Size(max = 150) String provider,
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate,
        @Size(max = 5000) String terms) {

    /** Reported as field "endAfterStart" when it fails. */
    @AssertTrue(message = "endDate must be after startDate")
    public boolean isEndAfterStart() {
        return startDate == null || endDate == null || endDate.isAfter(startDate);
    }
}
