package com.ecommerce.dto;

import java.math.BigDecimal;

/**
 * Aggregate store statistics returned for the Admin Dashboard overview.
 * All counts and revenue totals are aggregated in PostgreSQL without loading full entities.
 */
public record AdminDashboardStatsResponse(
        long totalOrders,
        BigDecimal totalRevenue,
        long totalCustomers,
        long totalProducts,
        long activeProducts,
        long pendingOrders,
        long pendingPaymentOrders,
        long placedOrders,
        long confirmedOrders,
        long processingOrders,
        long shippedOrders,
        long deliveredOrders,
        long cancelledOrders,
        long codOrders,
        long razorpayOrders,
        long paidOrders,
        long unpaidOrders,
        long partiallyPaidOrders
) {
}
