package com.ecommerce.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for guest order retrieval requiring both order number and customer email.
 */
public record OrderLookupRequest(
        @NotBlank(message = "Order number is required")
        @Size(max = 32, message = "Order number must not exceed 32 characters")
        String orderNumber,

        @NotBlank(message = "Customer email is required")
        @Email(message = "Please enter a valid email address")
        @Size(max = 180, message = "Email must not exceed 180 characters")
        String customerEmail
) {
}
