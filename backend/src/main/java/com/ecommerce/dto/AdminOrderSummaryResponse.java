package com.ecommerce.dto;

import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Admin-facing order summary row for paginated order management tables and recent orders.
 * Omits unnecessary sensitive fields such as password hashes or idempotency tokens.
 */
public record AdminOrderSummaryResponse(
        Long id,
        String orderNumber,
        String customerName,
        String customerEmail,
        OrderStatus status,
        PaymentMethod paymentMethod,
        PaymentStatus paymentStatus,
        Integer totalUnits,
        BigDecimal totalAmount,
        Instant createdAt,
        Instant updatedAt,
        int sellerOrderCount,
        String sellerNames,
        String fulfillmentSummary
) {
    public AdminOrderSummaryResponse(
            Long id,
            String orderNumber,
            String customerName,
            String customerEmail,
            OrderStatus status,
            PaymentMethod paymentMethod,
            PaymentStatus paymentStatus,
            Integer totalUnits,
            BigDecimal totalAmount,
            Instant createdAt,
            Instant updatedAt
    ) {
        this(
                id,
                orderNumber,
                customerName,
                customerEmail,
                status,
                paymentMethod,
                paymentStatus,
                totalUnits,
                totalAmount,
                createdAt,
                updatedAt,
                1,
                null,
                null
        );
    }
}
