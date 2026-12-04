package com.ecommerce.dto;

import com.ecommerce.entity.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Checkout request payload. Prices and totals are always computed authoritatively
 * on the server from live PostgreSQL product records.
 */
public record CreateOrderRequest(
        @Size(max = 80, message = "Idempotency key must not exceed 80 characters")
        String idempotencyKey,

        @NotBlank(message = "Full name is required")
        @Size(max = 120, message = "Full name must not exceed 120 characters")
        String customerName,

        @NotBlank(message = "Email address is required")
        @Email(message = "Please enter a valid email address")
        @Size(max = 180, message = "Email must not exceed 180 characters")
        String customerEmail,

        @NotBlank(message = "Phone number is required")
        @Pattern(
                regexp = "^[0-9+\\-()\\s]{7,20}$",
                message = "Please enter a valid phone number (7 to 20 digits)"
        )
        String customerPhone,

        @NotNull(message = "Shipping address is required")
        @Valid
        ShippingAddressRequest shippingAddress,

        @NotEmpty(message = "Order must contain at least one item")
        @Valid
        List<OrderItemRequest> items,

        PaymentMethod paymentMethod
) {
    public CreateOrderRequest(
            String idempotencyKey,
            String customerName,
            String customerEmail,
            String customerPhone,
            ShippingAddressRequest shippingAddress,
            List<OrderItemRequest> items
    ) {
        this(idempotencyKey, customerName, customerEmail, customerPhone, shippingAddress, items, null);
    }
}
