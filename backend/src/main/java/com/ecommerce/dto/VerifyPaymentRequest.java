package com.ecommerce.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Payload sent after Razorpay Checkout finishes so the backend can verify the HMAC-SHA256 signature.
 */
public record VerifyPaymentRequest(
        @NotBlank(message = "Order number is required")
        @Size(max = 32)
        String orderNumber,

        @NotBlank(message = "Razorpay order ID is required")
        @Size(max = 80)
        String razorpayOrderId,

        @NotBlank(message = "Razorpay payment ID is required")
        @Size(max = 80)
        String razorpayPaymentId,

        @NotBlank(message = "Razorpay payment signature is required")
        @Size(max = 256)
        String razorpaySignature,

        @Size(max = 180)
        String customerEmail
) {
}
