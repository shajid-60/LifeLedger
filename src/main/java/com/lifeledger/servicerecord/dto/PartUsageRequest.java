package com.lifeledger.servicerecord.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * One part used in a service.
 *
 * @param genuine defaults to true when omitted
 */
public record PartUsageRequest(
        @NotNull Long partId,
        @NotNull @Positive @Max(1000) Integer quantity,
        Boolean genuine) {

    public boolean genuineOrDefault() {
        return genuine == null || genuine;
    }
}
