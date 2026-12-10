package com.ecommerce.service;

import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.SellerOrder;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Shared state-machine, commission, cancellation-policy, and parent-order status aggregation
 * rules reused across OrderService, PaymentService, SellerOrderService, and AdminOrderService.
 */
public final class OrderFulfillmentSupport {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private static final Map<OrderStatus, List<OrderStatus>> ADMIN_TRANSITIONS = Map.of(
            OrderStatus.PENDING_PAYMENT, List.of(OrderStatus.CANCELLED),
            OrderStatus.PLACED, List.of(OrderStatus.CONFIRMED, OrderStatus.CANCELLED),
            OrderStatus.CONFIRMED, List.of(OrderStatus.PROCESSING, OrderStatus.SHIPPED, OrderStatus.CANCELLED),
            OrderStatus.PROCESSING, List.of(OrderStatus.SHIPPED, OrderStatus.CANCELLED),
            OrderStatus.SHIPPED, List.of(OrderStatus.DELIVERED),
            OrderStatus.DELIVERED, List.of(),
            OrderStatus.CANCELLED, List.of()
    );

    private static final Map<OrderStatus, Integer> ACTIVE_STAGE_RANK = Map.of(
            OrderStatus.PENDING_PAYMENT, 0,
            OrderStatus.PLACED, 1,
            OrderStatus.CONFIRMED, 2,
            OrderStatus.PROCESSING, 3,
            OrderStatus.SHIPPED, 4,
            OrderStatus.DELIVERED, 5
    );

    public record CommissionBreakdown(
            BigDecimal rate,
            BigDecimal commissionAmount,
            BigDecimal netSellerAmount
    ) {
    }

    private OrderFulfillmentSupport() {
    }

    public static List<OrderStatus> getAllowedNextStatusesForAdmin(OrderStatus currentStatus) {
        if (currentStatus == null) {
            return List.of();
        }
        return ADMIN_TRANSITIONS.getOrDefault(currentStatus, List.of());
    }

    public static List<OrderStatus> getAllowedNextStatusesForSeller(
            OrderStatus currentStatus,
            PaymentStatus paymentStatus
    ) {
        if (currentStatus == null || currentStatus == OrderStatus.PENDING_PAYMENT) {
            return List.of();
        }
        List<OrderStatus> candidates = ADMIN_TRANSITIONS.getOrDefault(currentStatus, List.of());
        if (candidates.isEmpty()) {
            return List.of();
        }
        boolean allowCancel = isSellerCancellable(currentStatus, paymentStatus);
        return candidates.stream()
                .filter(target -> target != OrderStatus.CANCELLED || allowCancel)
                .toList();
    }

    public static boolean isSellerCancellable(OrderStatus currentStatus, PaymentStatus paymentStatus) {
        if (currentStatus == null || paymentStatus == PaymentStatus.PAID) {
            return false;
        }
        return currentStatus == OrderStatus.PLACED
                || currentStatus == OrderStatus.CONFIRMED
                || currentStatus == OrderStatus.PROCESSING;
    }

    public static CommissionBreakdown calculateCommission(BigDecimal subtotal, BigDecimal rawCommissionRate) {
        BigDecimal safeSubtotal = (subtotal != null ? subtotal : BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal rate = (rawCommissionRate != null ? rawCommissionRate : BigDecimal.ZERO)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        if (rate.compareTo(HUNDRED) > 0) {
            rate = HUNDRED.setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal commissionAmount = safeSubtotal
                .multiply(rate)
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
        if (commissionAmount.compareTo(safeSubtotal) > 0) {
            commissionAmount = safeSubtotal;
        }
        BigDecimal netSellerAmount = safeSubtotal.subtract(commissionAmount).setScale(2, RoundingMode.HALF_UP);
        return new CommissionBreakdown(rate, commissionAmount, netSellerAmount);
    }

    public static void applySubOrderTransition(
            SellerOrder subOrder,
            OrderStatus targetStatus,
            String trackingNumber,
            String carrierName,
            String cancellationReason,
            Instant timestamp
    ) {
        Instant now = timestamp != null ? timestamp : Instant.now();
        subOrder.setStatus(targetStatus);
        if (targetStatus == OrderStatus.CONFIRMED && subOrder.getConfirmedAt() == null) {
            subOrder.setConfirmedAt(now);
        } else if (targetStatus == OrderStatus.SHIPPED) {
            if (subOrder.getConfirmedAt() == null) {
                subOrder.setConfirmedAt(now);
            }
            if (subOrder.getShippedAt() == null) {
                subOrder.setShippedAt(now);
            }
            String cleanTracking = normalizeOptional(trackingNumber);
            String cleanCarrier = normalizeOptional(carrierName);
            if (cleanTracking != null) {
                subOrder.setTrackingNumber(cleanTracking);
            }
            if (cleanCarrier != null) {
                subOrder.setCarrierName(cleanCarrier);
            }
        } else if (targetStatus == OrderStatus.DELIVERED) {
            if (subOrder.getConfirmedAt() == null) {
                subOrder.setConfirmedAt(now);
            }
            if (subOrder.getShippedAt() == null) {
                subOrder.setShippedAt(now);
            }
            if (subOrder.getDeliveredAt() == null) {
                subOrder.setDeliveredAt(now);
            }
        } else if (targetStatus == OrderStatus.CANCELLED) {
            if (subOrder.getCancelledAt() == null) {
                subOrder.setCancelledAt(now);
            }
            String cleanReason = normalizeOptional(cancellationReason);
            if (cleanReason != null) {
                subOrder.setCancellationReason(cleanReason);
            }
        }
    }

    public static OrderStatus deriveParentStatus(List<SellerOrder> subOrders, OrderStatus fallbackStatus) {
        if (subOrders == null || subOrders.isEmpty()) {
            return fallbackStatus;
        }

        List<SellerOrder> active = subOrders.stream()
                .filter(so -> so.getStatus() != OrderStatus.CANCELLED)
                .toList();
        if (active.isEmpty()) {
            return OrderStatus.CANCELLED;
        }

        return active.stream()
                .map(SellerOrder::getStatus)
                .min(Comparator.comparingInt(status -> ACTIVE_STAGE_RANK.getOrDefault(status, 0)))
                .orElse(fallbackStatus);
    }

    public static void recalculateParentStatus(Order parentOrder) {
        if (parentOrder == null) {
            return;
        }
        OrderStatus derived = deriveParentStatus(parentOrder.getSellerOrders(), parentOrder.getStatus());
        if (derived != null) {
            parentOrder.setStatus(derived);
        }
    }

    public static String buildFulfillmentSummary(List<SellerOrder> subOrders) {
        if (subOrders == null || subOrders.isEmpty()) {
            return null;
        }
        int total = subOrders.size();
        if (total == 1) {
            String sellerName = subOrders.get(0).getSellerNameSnapshot();
            return sellerName != null && !sellerName.isBlank()
                    ? "1 shipment (" + sellerName + ")"
                    : "1 seller shipment";
        }

        long delivered = subOrders.stream().filter(so -> so.getStatus() == OrderStatus.DELIVERED).count();
        long shipped = subOrders.stream().filter(so -> so.getStatus() == OrderStatus.SHIPPED).count();
        long preparing = subOrders.stream().filter(so ->
                so.getStatus() == OrderStatus.PLACED
                        || so.getStatus() == OrderStatus.CONFIRMED
                        || so.getStatus() == OrderStatus.PROCESSING).count();
        long cancelled = subOrders.stream().filter(so -> so.getStatus() == OrderStatus.CANCELLED).count();
        long pendingPayment = subOrders.stream().filter(so -> so.getStatus() == OrderStatus.PENDING_PAYMENT).count();

        List<String> parts = new ArrayList<>();
        if (delivered > 0) parts.add(delivered + " delivered");
        if (shipped > 0) parts.add(shipped + " shipped");
        if (preparing > 0) parts.add(preparing + " preparing");
        if (cancelled > 0) parts.add(cancelled + " cancelled");
        if (pendingPayment > 0) parts.add(pendingPayment + " awaiting payment");

        return total + " seller shipments" + (parts.isEmpty() ? "" : ": " + String.join(", ", parts));
    }

    public static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
