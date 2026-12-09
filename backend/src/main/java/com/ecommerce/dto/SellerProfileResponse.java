package com.ecommerce.dto;

import com.ecommerce.entity.BusinessType;
import com.ecommerce.entity.KycDocumentType;
import com.ecommerce.entity.SellerApprovalStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Complete seller storefront profile and KYC verification summary returned to the owning seller
 * or an authorized platform administrator.
 */
public record SellerProfileResponse(
        Long id,
        String shopName,
        String slug,
        String ownerName,
        String businessName,
        BusinessType businessType,
        String description,
        String accountEmail,
        String supportEmail,
        String supportPhone,
        String addressLine1,
        String addressLine2,
        String city,
        String state,
        String postalCode,
        String serviceCities,
        String panMasked,
        String gstin,
        SellerApprovalStatus approvalStatus,
        Boolean houseSeller,
        Boolean active,
        boolean operational,
        boolean userActive,
        BigDecimal commissionRate,
        String rejectionReason,
        String suspensionReason,
        Instant approvedAt,
        Instant reviewedAt,
        Instant suspendedAt,
        Instant createdAt,
        Instant updatedAt,
        boolean gstRequired,
        List<KycDocumentType> missingRequiredDocuments,
        List<SellerKycDocumentResponse> kycDocuments
) {
}
