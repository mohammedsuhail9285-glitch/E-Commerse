package com.ecommerce.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

/**
 * Request to initiate a Razorpay payment order for either a new cart checkout
 * or an existing unpaid PENDING_PAYMENT ShopSphere order retry.
 */
public record CreatePaymentOrderRequest(
        @Size(max = 32, message = "Order number must not exceed 32 characters")
        String existingOrderNumber,

        @Size(max = 180, message = "Customer email must not exceed 180 characters")
        String guestEmail,

        @Valid
        CreateOrderRequest order
) {
}
