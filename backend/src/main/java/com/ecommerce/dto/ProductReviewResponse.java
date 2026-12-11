package com.ecommerce.dto;

import com.ecommerce.entity.ProductReviewStatus;
import java.time.Instant;

public record ProductReviewResponse(
        Long id,
        Long productId,
        Long orderItemId,
        String productName,
        String reviewerName,
        Integer rating,
        String title,
        String body,
        ProductReviewStatus status,
        String moderationNote,
        boolean verifiedPurchase,
        Instant createdAt,
        Instant updatedAt,
        Instant moderatedAt
) {
}
