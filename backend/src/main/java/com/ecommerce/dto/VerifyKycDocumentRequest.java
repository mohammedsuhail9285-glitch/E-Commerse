package com.ecommerce.dto;

import com.ecommerce.entity.KycVerificationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Administrative decision payload for verifying or rejecting a single seller KYC document.
 */
public record VerifyKycDocumentRequest(
        @NotNull(message = "Verification status is required")
        KycVerificationStatus status,

        @Size(max = 500, message = "Review notes must not exceed 500 characters")
        String reviewNotes
) {
}
