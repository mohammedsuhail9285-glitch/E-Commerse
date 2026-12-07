package com.ecommerce.dto;

/**
 * Confirmation payload returned after an administrator password rotation.
 */
public record ChangePasswordResponse(
        String message,
        boolean reauthenticationRequired
) {
}
