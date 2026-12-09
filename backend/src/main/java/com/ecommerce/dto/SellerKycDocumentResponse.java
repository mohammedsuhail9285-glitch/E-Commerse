package com.ecommerce.dto;

import com.ecommerce.entity.KycDocumentType;
import com.ecommerce.entity.KycVerificationStatus;
import java.time.Instant;

/**
 * Authorized seller/admin metadata view of a private KYC document.
 * Intentionally excludes internal cloud storage keys and public CDN URLs.
 */
public record SellerKycDocumentResponse(
        Long id,
        KycDocumentType documentType,
        String documentReference,
        String contentType,
        String originalFilename,
        Long byteSize,
        KycVerificationStatus verificationStatus,
        String reviewNotes,
        Instant verifiedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
