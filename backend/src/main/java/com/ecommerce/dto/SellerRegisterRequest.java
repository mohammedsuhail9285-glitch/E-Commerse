package com.ecommerce.dto;

import com.ecommerce.entity.BusinessType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Seller self-registration request capturing owner credentials, business identity,
 * regional service cities, PAN, and optional conditional GSTIN.
 * Sensitive fields are redacted in {@link #toString()}.
 */
public record SellerRegisterRequest(
        @NotBlank(message = "Owner full name is required")
        @Size(min = 2, max = 120, message = "Owner name must be between 2 and 120 characters")
        String ownerName,

        @NotBlank(message = "Email address is required")
        @Email(message = "Please enter a valid email address")
        @Size(max = 180, message = "Email must not exceed 180 characters")
        String email,

        @NotBlank(message = "Contact phone number is required")
        @Pattern(
                regexp = "^[0-9+\\-()\\s]{7,20}$",
                message = "Please enter a valid phone number (7 to 20 characters)"
        )
        String phone,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        String password,

        @NotBlank(message = "Shop name is required")
        @Size(min = 2, max = 150, message = "Shop name must be between 2 and 150 characters")
        String shopName,

        @NotBlank(message = "Legal business name is required")
        @Size(min = 2, max = 160, message = "Business name must be between 2 and 160 characters")
        String businessName,

        @NotNull(message = "Business type is required")
        BusinessType businessType,

        @Size(max = 1000, message = "Description must not exceed 1000 characters")
        String description,

        @Email(message = "Please enter a valid support email address")
        @Size(max = 180, message = "Support email must not exceed 180 characters")
        String supportEmail,

        @Pattern(
                regexp = "^$|^[0-9+\\-()\\s]{7,20}$",
                message = "Please enter a valid support phone number (7 to 20 characters)"
        )
        String supportPhone,

        @NotBlank(message = "Business address line 1 is required")
        @Size(max = 200, message = "Address line 1 must not exceed 200 characters")
        String addressLine1,

        @Size(max = 200, message = "Address line 2 must not exceed 200 characters")
        String addressLine2,

        @NotBlank(message = "City is required")
        @Size(max = 100, message = "City must not exceed 100 characters")
        String city,

        @NotBlank(message = "State is required")
        @Size(max = 100, message = "State must not exceed 100 characters")
        String state,

        @NotBlank(message = "Postal code is required")
        @Pattern(
                regexp = "^[A-Za-z0-9\\s-]{4,12}$",
                message = "Postal code must be 4 to 12 alphanumeric characters"
        )
        String postalCode,

        @NotBlank(message = "At least one service city is required")
        @Size(max = 500, message = "Service cities must not exceed 500 characters")
        String serviceCities,

        @NotBlank(message = "PAN number is required")
        @Pattern(
                regexp = "^[A-Za-z]{5}[0-9]{4}[A-Za-z]$",
                message = "Please enter a valid 10-character Indian PAN (for example, ABCDE1234F)"
        )
        String panNumber,

        @Pattern(
                regexp = "^$|^[0-9]{2}[A-Za-z]{5}[0-9]{4}[A-Za-z][1-9A-Za-z][Zz][0-9A-Za-z]$",
                message = "Please enter a valid 15-character GSTIN or leave it blank if unregistered"
        )
        String gstin
) {
    @Override
    public String toString() {
        return "SellerRegisterRequest[ownerName=" + ownerName
                + ", shopName=" + shopName
                + ", businessType=" + businessType
                + ", password=[PROTECTED], panNumber=[PROTECTED], gstin=[PROTECTED]]";
    }
}
