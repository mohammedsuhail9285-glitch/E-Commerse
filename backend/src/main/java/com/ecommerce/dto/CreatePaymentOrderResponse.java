package com.ecommerce.dto;

import java.time.Instant;

/**
 * Safe Razorpay payment initialization payload returned to the frontend checkout modal
 * (contains public keyId only; never exposes RAZORPAY_KEY_SECRET).
 */
public record CreatePaymentOrderResponse(
        OrderResponse order,
        String keyId,
        String razorpayOrderId,
        Long amountPaise,
        String currency,
        String provider,
        Instant paymentExpiresAt
) {
}
