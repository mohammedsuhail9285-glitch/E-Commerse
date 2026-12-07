package com.ecommerce.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for an authenticated administrator updating their own password.
 * Redacts all secret fields in {@link #toString()}.
 */
public record ChangePasswordRequest(
        @NotBlank(message = "Current password is required")
        @Size(max = 72, message = "Current password must not exceed 72 characters")
        String currentPassword,

        @NotBlank(message = "New password is required")
        @Size(min = 12, max = 72, message = "New password must be between 12 and 72 characters")
        String newPassword,

        @NotBlank(message = "Password confirmation is required")
        @Size(max = 72, message = "Password confirmation must not exceed 72 characters")
        String confirmPassword
) {
    @Override
    public String toString() {
        return "ChangePasswordRequest[currentPassword=[PROTECTED], newPassword=[PROTECTED], confirmPassword=[PROTECTED]]";
    }
}
