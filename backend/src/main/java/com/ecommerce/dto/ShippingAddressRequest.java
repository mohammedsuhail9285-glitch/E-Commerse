package com.ecommerce.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Shipping address details supplied during checkout.
 */
public record ShippingAddressRequest(
        @NotBlank(message = "Address line 1 is required")
        @Size(max = 200, message = "Address line 1 must not exceed 200 characters")
        String addressLine1,

        @Size(max = 200, message = "Address line 2 must not exceed 200 characters")
        String addressLine2,

        @NotBlank(message = "City is required")
        @Size(max = 100, message = "City must not exceed 100 characters")
        String city,

        @NotBlank(message = "State is required")
        @Size(max = 100, message = "State must not exceed 100 characters")
        String state,

        @NotBlank(message = "Postal code is required")
        @Pattern(
                regexp = "^[A-Za-z0-9\\s-]{4,12}$",
                message = "Postal code must be 4 to 12 alphanumeric characters"
        )
        String postalCode,

        @NotBlank(message = "Country is required")
        @Size(max = 80, message = "Country must not exceed 80 characters")
        String country
) {
}
