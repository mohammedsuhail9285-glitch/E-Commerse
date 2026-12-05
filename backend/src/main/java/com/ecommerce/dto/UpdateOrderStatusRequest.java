package com.ecommerce.dto;

import com.ecommerce.entity.OrderStatus;
import jakarta.validation.constraints.NotNull;

/**
 * Request body for administrator order status transitions.
 */
public record UpdateOrderStatusRequest(
        @NotNull(message = "Order status is required.")
        OrderStatus status
) {
}
