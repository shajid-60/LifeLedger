package com.lifeledger.admin.dto;

import jakarta.validation.constraints.NotNull;

/** Body of {@code PATCH /admin/users/{id}/status}. */
public record UserStatusRequest(@NotNull Boolean enabled) {
}
