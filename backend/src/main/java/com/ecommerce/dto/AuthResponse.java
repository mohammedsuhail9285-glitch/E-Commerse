package com.ecommerce.dto;

/**
 * Authentication response returned on registration and login alongside the HttpOnly session cookie.
 */
public record AuthResponse(
        UserResponse user,
        boolean authenticated,
        String message,
        long expiresInSeconds
) {
}
