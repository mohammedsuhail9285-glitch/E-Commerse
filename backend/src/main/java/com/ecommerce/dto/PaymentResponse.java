package com.ecommerce.dto;

import com.ecommerce.entity.PaymentStatus;
import java.time.Instant;

/**
 * Payment verification or status update response linked to the updated ShopSphere order.
 */
public record PaymentResponse(
        boolean verified,
        boolean alreadyProcessed,
        String message,
        String razorpayOrderId,
        String razorpayPaymentId,
        PaymentStatus paymentStatus,
        Long amountPaise,
        String currency,
        Instant verifiedAt,
        OrderResponse order
) {
}
