package com.ecommerce.dto;

import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Lightweight order summary DTO returned for authenticated customer order history and admin oversight.
 */
public record OrderSummaryResponse(
        Long id,
        String orderNumber,
        OrderStatus status,
        PaymentMethod paymentMethod,
        PaymentStatus paymentStatus,
        Integer totalUnits,
        BigDecimal totalAmount,
        Instant createdAt
) {
}
