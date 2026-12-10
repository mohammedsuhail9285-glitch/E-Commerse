package com.ecommerce.dto;

import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Grouped DTO contracts for customer split-shipment summaries, seller fulfilment views,
 * seller dashboard statistics, and admin per-shipment moderation.
 */
public final class SellerOrderPayloads {

    private SellerOrderPayloads() {
    }

    /** Collection facts safe to expose to the buyer and the shipment's seller. */
    public record ShipmentCodCollectionResponse(
            BigDecimal amount,
            Instant collectedAt
    ) {
    }

    /**
     * Customer-facing view of one seller shipment inside a parent order.
     */
    public record BuyerSellerOrderResponse(
            Long id,
            String subOrderNumber,
            Long sellerId,
            String sellerName,
            String sellerSlug,
            OrderStatus status,
            Integer totalUnits,
            BigDecimal subtotalAmount,
            String trackingNumber,
            String carrierName,
            String cancellationReason,
            Instant confirmedAt,
            Instant shippedAt,
            Instant deliveredAt,
            Instant cancelledAt,
            List<OrderItemResponse> items,
            PaymentStatus paymentStatus,
            ShipmentCodCollectionResponse codCollection
    ) {
    }

    /**
     * Admin-facing detail view of one seller shipment including commission snapshot and transitions.
     */
    public record AdminSellerOrderDetailResponse(
            Long id,
            String subOrderNumber,
            Long sellerId,
            String sellerName,
            String sellerSlug,
            boolean houseSeller,
            OrderStatus status,
            Integer totalUnits,
            BigDecimal subtotalAmount,
            BigDecimal commissionRate,
            BigDecimal commissionAmount,
            BigDecimal netSellerAmount,
            String trackingNumber,
            String carrierName,
            String cancellationReason,
            Instant confirmedAt,
            Instant shippedAt,
            Instant deliveredAt,
            Instant cancelledAt,
            List<OrderItemResponse> items,
            List<OrderStatus> allowedNextStatuses,
            ShipmentCodCollectionResponse codCollection,
            String collectedByAdmin
    ) {
    }

    /**
     * Seller portal KPI counts and paid revenue totals scoped strictly to one storefront.
     */
    public record SellerOrderDashboardStatsResponse(
            long totalOrders,
            long placedOrders,
            long confirmedOrders,
            long processingOrders,
            long shippedOrders,
            long deliveredOrders,
            long cancelledOrders,
            long actionableOrders,
            BigDecimal paidGrossRevenue,
            BigDecimal paidNetEarnings
    ) {
    }

    /**
     * Paginated seller order row intentionally omitting customerEmail for buyer privacy.
     */
    public record SellerOrderSummaryResponse(
            Long id,
            String subOrderNumber,
            String parentOrderNumber,
            OrderStatus status,
            PaymentMethod paymentMethod,
            PaymentStatus paymentStatus,
            String customerName,
            String shippingCity,
            String shippingState,
            Integer totalUnits,
            BigDecimal subtotalAmount,
            BigDecimal commissionRate,
            BigDecimal commissionAmount,
            BigDecimal netSellerAmount,
            String trackingNumber,
            String carrierName,
            boolean codCollected,
            BigDecimal codCollectedAmount,
            Instant codCollectedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    /**
     * Complete seller order detail payload intentionally omitting customerEmail while providing
     * delivery contact, shipping address, seller-owned items, commission breakdown, and allowed transitions.
     */
    public record SellerOrderDetailResponse(
            Long id,
            String subOrderNumber,
            String parentOrderNumber,
            OrderStatus status,
            PaymentMethod paymentMethod,
            PaymentStatus paymentStatus,
            String customerName,
            String customerPhone,
            ShippingAddressResponse shippingAddress,
            Integer totalUnits,
            BigDecimal subtotalAmount,
            BigDecimal commissionRate,
            BigDecimal commissionAmount,
            BigDecimal netSellerAmount,
            String trackingNumber,
            String carrierName,
            String cancellationReason,
            Instant paidAt,
            Instant confirmedAt,
            Instant shippedAt,
            Instant deliveredAt,
            Instant cancelledAt,
            Instant createdAt,
            Instant updatedAt,
            List<OrderItemResponse> items,
            List<OrderStatus> allowedNextStatuses,
            boolean cancellable,
            boolean codCollected,
            BigDecimal codCollectedAmount,
            Instant codCollectedAt
    ) {
    }
}
