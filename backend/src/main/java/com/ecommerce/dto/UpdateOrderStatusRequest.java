package com.ecommerce.dto;

import com.ecommerce.entity.OrderStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request body for administrator and seller order status transitions, supporting optional
 * shipping tracking metadata or cancellation reason.
 */
public record UpdateOrderStatusRequest(
        @NotNull(message = "Order status is required.")
        OrderStatus status,

        @Size(max = 100, message = "Tracking number must not exceed 100 characters.")
        String trackingNumber,

        @Size(max = 80, message = "Carrier name must not exceed 80 characters.")
        String carrierName,

        @Size(max = 500, message = "Cancellation reason must not exceed 500 characters.")
        String cancellationReason
) {
    public UpdateOrderStatusRequest(OrderStatus status) {
        this(status, null, null, null);
    }
}
