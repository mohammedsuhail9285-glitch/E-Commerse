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
        Instant createdAt,
        int sellerOrderCount,
        String fulfillmentSummary
) {
    public OrderSummaryResponse(
            Long id,
            String orderNumber,
            OrderStatus status,
            PaymentMethod paymentMethod,
            PaymentStatus paymentStatus,
            Integer totalUnits,
            BigDecimal totalAmount,
            Instant createdAt
    ) {
        this(
                id,
                orderNumber,
                status,
                paymentMethod,
                paymentStatus,
                totalUnits,
                totalAmount,
                createdAt,
                1,
                null
        );
    }
}
