package com.lifeledger.repairshop.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code PUT /repair-shops/{id}}; the licence number cannot change. */
public record RepairShopUpdateRequest(
        @NotBlank @Size(max = 150) String name,
        @NotBlank @Size(max = 255) String address) {
}
