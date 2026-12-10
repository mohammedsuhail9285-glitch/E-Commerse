package com.ecommerce.dto;

/**
 * Aggregate product inventory and moderation counts scoped strictly to the authenticated seller.
 */
public record SellerProductDashboardStatsResponse(
        long totalProducts,
        long liveProducts,
        long pendingReviewProducts,
        long rejectedProducts,
        long inactiveProducts,
        long outOfStockProducts,
        long lowStockProducts
) {
}
