package com.ecommerce.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional verification payload when a guest cancels an unpaid pending-payment order.
 */
public record CancelPendingOrderRequest(
        @Size(max = 180, message = "Customer email must not exceed 180 characters")
        String customerEmail
) {
}
