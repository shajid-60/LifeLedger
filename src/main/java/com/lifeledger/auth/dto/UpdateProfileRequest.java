package com.lifeledger.auth.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PUT /auth/me}. The email (the login name) cannot change. To change the
 * password, send both {@code currentPassword} and {@code newPassword}.
 */
public record UpdateProfileRequest(
        @NotBlank @Size(max = 100) String name,
        String currentPassword,
        @Size(min = 8, max = 72, message = "newPassword must be 8-72 characters")
        @Pattern(regexp = PasswordRules.PATTERN, message = PasswordRules.MESSAGE) String newPassword) {

    public boolean changesPassword() {
        return newPassword != null;
    }

    /** Reported as field "currentPasswordGiven" when it fails. */
    @AssertTrue(message = "currentPassword is required to set a new password")
    public boolean isCurrentPasswordGiven() {
        return newPassword == null || (currentPassword != null && !currentPassword.isBlank());
    }
}
