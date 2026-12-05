package com.ecommerce.dto;

import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Full administrative order detail payload including allowed status transitions.
 */
public record AdminOrderDetailResponse(
        Long id,
        String orderNumber,
        OrderStatus status,
        PaymentMethod paymentMethod,
        PaymentStatus paymentStatus,
        String customerName,
        String customerEmail,
        String customerPhone,
        boolean guestOrder,
        ShippingAddressResponse shippingAddress,
        Integer totalUnits,
        BigDecimal subtotalAmount,
        BigDecimal totalAmount,
        List<OrderItemResponse> items,
        Instant paidAt,
        Instant paymentExpiresAt,
        Instant createdAt,
        Instant updatedAt,
        List<OrderStatus> allowedNextStatuses
) {
}
