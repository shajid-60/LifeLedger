package com.lifeledger.servicerecord.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code DELETE /service-records/{id}}: records are voided, never deleted. */
public record VoidServiceRecordRequest(@NotBlank @Size(max = 500) String reason) {
}
