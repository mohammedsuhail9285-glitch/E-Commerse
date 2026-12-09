package com.ecommerce.dto;

import com.ecommerce.entity.BusinessType;
import com.ecommerce.entity.SellerApprovalStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Paginated summary row representing a seller account in the Admin Seller Management table.
 */
public record AdminSellerSummaryResponse(
        Long id,
        String shopName,
        String slug,
        String ownerName,
        String businessName,
        BusinessType businessType,
        String accountEmail,
        String city,
        String state,
        SellerApprovalStatus approvalStatus,
        Boolean houseSeller,
        Boolean active,
        boolean operational,
        BigDecimal commissionRate,
        int verifiedKycCount,
        int totalKycCount,
        Instant createdAt,
        Instant approvedAt
) {
}
