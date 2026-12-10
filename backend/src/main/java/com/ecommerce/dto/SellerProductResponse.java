package com.ecommerce.dto;

import com.ecommerce.entity.ProductApprovalStatus;
import com.ecommerce.entity.SellerApprovalStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Seller and admin product representation including moderation state, reason, and seller attribution.
 */
public record SellerProductResponse(
        Long id,
        String name,
        String description,
        BigDecimal price,
        String category,
        String brand,
        String sku,
        String imageUrl,
        Integer stockQuantity,
        Boolean active,
        ProductApprovalStatus approvalStatus,
        String moderationReason,
        Instant submittedForReviewAt,
        Instant moderatedAt,
        Long sellerId,
        String sellerName,
        String sellerSlug,
        Boolean houseSeller,
        SellerApprovalStatus sellerApprovalStatus,
        Boolean sellerActive,
        Instant createdAt,
        Instant updatedAt,
        List<ProductImageResponse> images
) {
    public SellerProductResponse {
        images = images == null ? List.of() : List.copyOf(images);
    }
}
