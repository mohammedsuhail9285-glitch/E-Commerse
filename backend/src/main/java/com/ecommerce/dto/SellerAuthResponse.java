package com.ecommerce.dto;

/**
 * Response returned immediately upon successful seller onboarding registration.
 */
public record SellerAuthResponse(
        UserResponse user,
        SellerProfileResponse seller,
        boolean authenticated,
        String message,
        long expiresInSeconds
) {
}
