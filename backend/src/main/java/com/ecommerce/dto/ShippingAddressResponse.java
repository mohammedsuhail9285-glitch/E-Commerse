package com.ecommerce.dto;

/**
 * Shipping address response snapshot.
 */
public record ShippingAddressResponse(
        String addressLine1,
        String addressLine2,
        String city,
        String state,
        String postalCode,
        String country
) {
}
