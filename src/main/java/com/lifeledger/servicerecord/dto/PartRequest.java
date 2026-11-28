package com.lifeledger.servicerecord.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /parts}. Part number and kind are stored upper-case. */
public record PartRequest(
        @NotBlank @Size(max = 150) String name,
        @NotBlank @Size(max = 100) String partNumber,
        @NotBlank @Size(max = 50) String kind) {
}
