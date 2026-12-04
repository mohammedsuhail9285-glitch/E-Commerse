package com.ecommerce.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Payload submitted when Razorpay Checkout fails or is dismissed by the customer.
 */
public record RecordPaymentFailureRequest(
        @NotBlank(message = "Order number is required")
        @Size(max = 32)
        String orderNumber,

        @Size(max = 80)
        String razorpayOrderId,

        @Size(max = 80)
        String razorpayPaymentId,

        @Size(max = 100)
        String errorCode,

        @Size(max = 500)
        String errorDescription,

        boolean cancelled,

        @Size(max = 180)
        String customerEmail
) {
}
