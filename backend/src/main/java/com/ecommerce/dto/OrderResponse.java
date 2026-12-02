package com.ecommerce.dto;

import com.ecommerce.entity.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Complete saved order response including customer details, shipping snapshot, and line items.
 */
public record OrderResponse(
        Long id,
        String orderNumber,
        OrderStatus status,
        String customerName,
        String customerEmail,
        String customerPhone,
        ShippingAddressResponse shippingAddress,
        Integer totalUnits,
        BigDecimal subtotalAmount,
        BigDecimal totalAmount,
        List<OrderItemResponse> items,
        Instant createdAt,
        Instant updatedAt
) {
}
