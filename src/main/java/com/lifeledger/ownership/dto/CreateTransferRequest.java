package com.lifeledger.ownership.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /ownership-transfers}. */
public record CreateTransferRequest(
        @NotNull Long productId,
        @NotBlank @Email @Size(max = 255) String recipientEmail) {
}
