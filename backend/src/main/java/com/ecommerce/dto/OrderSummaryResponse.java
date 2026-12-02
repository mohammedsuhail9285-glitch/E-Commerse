package com.ecommerce.dto;

import com.ecommerce.entity.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Lightweight order summary DTO reserved for authenticated customer/admin order history in Phase 5+.
 */
public record OrderSummaryResponse(
        Long id,
        String orderNumber,
        OrderStatus status,
        Integer totalUnits,
        BigDecimal totalAmount,
        Instant createdAt
) {
}
