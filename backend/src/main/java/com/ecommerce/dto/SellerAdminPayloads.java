package com.ecommerce.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Administrative decision payloads for seller approval, rejection, suspension, and commission configuration.
 */
public final class SellerAdminPayloads {

    private SellerAdminPayloads() {
    }

    public record SellerModerationReasonRequest(
            @NotBlank(message = "A reason is required")
            @Size(min = 5, max = 500, message = "Reason must be between 5 and 500 characters")
            String reason
    ) {
    }

    public record SellerApproveRequest(
            @DecimalMin(value = "0.00", message = "Commission rate cannot be negative")
            @DecimalMax(value = "50.00", message = "Commission rate must not exceed 50.00%")
            @Digits(integer = 2, fraction = 2, message = "Commission rate can have at most 2 decimal places")
            BigDecimal commissionRate
    ) {
    }

    public record SellerCommissionRequest(
            @NotNull(message = "Commission rate is required")
            @DecimalMin(value = "0.00", message = "Commission rate cannot be negative")
            @DecimalMax(value = "50.00", message = "Commission rate must not exceed 50.00%")
            @Digits(integer = 2, fraction = 2, message = "Commission rate can have at most 2 decimal places")
            BigDecimal commissionRate
    ) {
    }
}
