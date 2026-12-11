package com.ecommerce.dto;

import java.time.Instant;

public record EligibleReviewPurchaseResponse(
        Long orderItemId,
        Long productId,
        String productName,
        String sellerName,
        Instant deliveredAt
) {
}
