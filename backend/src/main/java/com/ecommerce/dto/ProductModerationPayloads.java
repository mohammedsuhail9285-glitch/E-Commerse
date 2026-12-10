package com.ecommerce.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Request payloads for seller quick inventory/status updates and admin product moderation.
 */
public final class ProductModerationPayloads {

    private ProductModerationPayloads() {
    }

    public record ProductStatusUpdateRequest(
            @NotNull(message = "Active status is required")
            Boolean active
    ) {
    }

    public record SellerInventoryUpdateRequest(
            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.01", message = "Price must be greater than zero")
            @Digits(integer = 10, fraction = 2, message = "Price must have at most 10 integer digits and 2 decimal places")
            BigDecimal price,

            @NotNull(message = "Stock quantity is required")
            @Min(value = 0, message = "Stock quantity cannot be negative")
            Integer stockQuantity
    ) {
    }

    public record ProductApproveRequest(
            @Size(max = 500, message = "Note must not exceed 500 characters")
            String note
    ) {
    }

    public record ProductRejectRequest(
            @NotBlank(message = "Rejection reason is required")
            @Size(min = 5, max = 500, message = "Rejection reason must be between 5 and 500 characters")
            String reason
    ) {
    }
}
