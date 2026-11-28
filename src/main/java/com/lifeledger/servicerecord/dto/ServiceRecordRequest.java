package com.lifeledger.servicerecord.dto;

import com.lifeledger.servicerecord.domain.ServiceType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Body of {@code POST /products/{productId}/service-records} and {@code PUT /service-records/{id}}. */
public record ServiceRecordRequest(
        @NotNull @PastOrPresent LocalDate serviceDate,
        @NotNull ServiceType serviceType,
        @NotBlank @Size(max = 5000) String description,
        @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal cost,
        @Size(max = 500) @Pattern(regexp = "^https?://\\S+$", message = "must be an http(s) URL") String evidenceUrl,
        @Size(max = 50) List<@Valid @NotNull PartUsageRequest> parts) {

    public List<PartUsageRequest> partsOrEmpty() {
        return parts == null ? List.of() : parts;
    }
}
