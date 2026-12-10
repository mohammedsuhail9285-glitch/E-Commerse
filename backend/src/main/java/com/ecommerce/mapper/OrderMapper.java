package com.ecommerce.mapper;

import com.ecommerce.dto.AdminOrderDetailResponse;
import com.ecommerce.dto.AdminOrderSummaryResponse;
import com.ecommerce.dto.OrderItemResponse;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.OrderSummaryResponse;
import com.ecommerce.dto.SellerOrderPayloads.AdminSellerOrderDetailResponse;
import com.ecommerce.dto.SellerOrderPayloads.BuyerSellerOrderResponse;
import com.ecommerce.dto.SellerOrderPayloads.SellerOrderDetailResponse;
import com.ecommerce.dto.SellerOrderPayloads.SellerOrderSummaryResponse;
import com.ecommerce.dto.SellerOrderPayloads.ShipmentCodCollectionResponse;
import com.ecommerce.dto.ShippingAddressRequest;
import com.ecommerce.dto.ShippingAddressResponse;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.entity.ShippingAddress;
import com.ecommerce.service.OrderFulfillmentSupport;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Maps between {@link Order}, {@link SellerOrder}, and {@link OrderItem} JPA entities and API DTOs.
 * Seller-facing mappers strictly omit buyer email addresses to protect customer privacy.
 */
public final class OrderMapper {

    private OrderMapper() {
    }

    public static ShippingAddress toEmbeddedAddress(ShippingAddressRequest request) {
        ShippingAddress address = new ShippingAddress();
        address.setAddressLine1(request.addressLine1().trim());
        address.setAddressLine2(normalizeOptional(request.addressLine2()));
        address.setCity(request.city().trim());
        address.setState(request.state().trim());
        address.setPostalCode(request.postalCode().trim());
        address.setCountry(request.country().trim());
        return address;
    }

    public static OrderResponse toResponse(Order order) {
        ShippingAddressResponse addressResponse = toAddressResponse(order.getShippingAddress());
        List<OrderItemResponse> itemResponses = toItemResponses(order.getItems());
        List<SellerOrder> subOrders = safeSubOrders(order);
        List<BuyerSellerOrderResponse> sellerOrderResponses = subOrders.stream()
                .map(OrderMapper::toBuyerSellerOrderResponse)
                .toList();

        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getStatus(),
                order.getPaymentMethod(),
                order.getPaymentStatus(),
                order.getCustomerName(),
                order.getCustomerEmail(),
                order.getCustomerPhone(),
                addressResponse,
                order.getTotalUnits(),
                order.getSubtotalAmount(),
                order.getTotalAmount(),
                itemResponses,
                order.getPaidAt(),
                order.getPaymentExpiresAt(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                sellerOrderResponses,
                OrderFulfillmentSupport.buildFulfillmentSummary(subOrders)
        );
    }

    public static AdminOrderSummaryResponse toAdminSummaryResponse(Order order) {
        List<SellerOrder> subOrders = safeSubOrders(order);
        int sellerCount = subOrders.isEmpty() ? 1 : subOrders.size();
        String sellerNames = subOrders.isEmpty()
                ? null
                : subOrders.stream()
                        .map(SellerOrder::getSellerNameSnapshot)
                        .distinct()
                        .collect(Collectors.joining(", "));
        return new AdminOrderSummaryResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getCustomerName(),
                order.getCustomerEmail(),
                order.getStatus(),
                order.getPaymentMethod(),
                order.getPaymentStatus(),
                order.getTotalUnits(),
                order.getTotalAmount(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                sellerCount,
                sellerNames,
                OrderFulfillmentSupport.buildFulfillmentSummary(subOrders)
        );
    }

    public static AdminOrderDetailResponse toAdminDetailResponse(
            Order order,
            List<OrderStatus> allowedNextStatuses
    ) {
        return toAdminDetailResponse(order, allowedNextStatuses, List.of());
    }

    public static AdminOrderDetailResponse toAdminDetailResponse(
            Order order,
            List<OrderStatus> allowedNextStatuses,
            List<Payment> payments
    ) {
        List<SellerOrder> subOrders = safeSubOrders(order);
        List<AdminSellerOrderDetailResponse> adminSellerOrders = subOrders.stream()
                .map(OrderMapper::toAdminSellerOrderDetail)
                .toList();
        Payment reviewPayment = payments == null
                ? null
                : payments.stream()
                        .filter(p -> Boolean.TRUE.equals(p.getManualReviewRequired()))
                        .findFirst()
                        .orElse(null);

        return new AdminOrderDetailResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getStatus(),
                order.getPaymentMethod(),
                order.getPaymentStatus(),
                order.getCustomerName(),
                order.getCustomerEmail(),
                order.getCustomerPhone(),
                order.getUser() == null,
                toAddressResponse(order.getShippingAddress()),
                order.getTotalUnits(),
                order.getSubtotalAmount(),
                order.getTotalAmount(),
                toItemResponses(order.getItems()),
                order.getPaidAt(),
                order.getPaymentExpiresAt(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                allowedNextStatuses,
                adminSellerOrders,
                OrderFulfillmentSupport.buildFulfillmentSummary(subOrders),
                reviewPayment != null,
                reviewPayment != null ? reviewPayment.getManualReviewReason() : null
        );
    }

    public static AdminSellerOrderDetailResponse toAdminSellerOrderDetail(SellerOrder subOrder) {
        var collection = subOrder.getCodCollection();
        List<OrderStatus> allowedNext = OrderFulfillmentSupport.getAllowedNextStatusesForAdmin(subOrder.getStatus());
        if (collection != null && subOrder.getParentOrder().getPaymentMethod() == PaymentMethod.COD) {
            allowedNext = allowedNext.stream().filter(status -> status != OrderStatus.CANCELLED).toList();
        }
        return new AdminSellerOrderDetailResponse(
                subOrder.getId(),
                subOrder.getSubOrderNumber(),
                subOrder.getSeller() != null ? subOrder.getSeller().getId() : null,
                subOrder.getSellerNameSnapshot(),
                subOrder.getSellerSlugSnapshot(),
                subOrder.getSeller() != null && Boolean.TRUE.equals(subOrder.getSeller().getHouseSeller()),
                subOrder.getStatus(),
                subOrder.getTotalUnits(),
                subOrder.getSubtotalAmount(),
                subOrder.getCommissionRate(),
                subOrder.getCommissionAmount(),
                subOrder.getNetSellerAmount(),
                subOrder.getTrackingNumber(),
                subOrder.getCarrierName(),
                subOrder.getCancellationReason(),
                subOrder.getConfirmedAt(),
                subOrder.getShippedAt(),
                subOrder.getDeliveredAt(),
                subOrder.getCancelledAt(),
                toItemResponses(subOrder.getItems()),
                allowedNext,
                toCodCollectionResponse(collection),
                collection != null && collection.getCollectedBy() != null
                        ? collection.getCollectedBy().getFullName()
                        : null
        );
    }

    public static BuyerSellerOrderResponse toBuyerSellerOrderResponse(SellerOrder subOrder) {
        var collection = subOrder.getCodCollection();
        Order parent = subOrder.getParentOrder();
        PaymentStatus shipmentPaymentStatus = parent.getPaymentMethod() == PaymentMethod.COD
                ? (collection != null ? PaymentStatus.PAID : PaymentStatus.UNPAID)
                : parent.getPaymentStatus();
        return new BuyerSellerOrderResponse(
                subOrder.getId(),
                subOrder.getSubOrderNumber(),
                subOrder.getSeller() != null ? subOrder.getSeller().getId() : null,
                subOrder.getSellerNameSnapshot(),
                subOrder.getSellerSlugSnapshot(),
                subOrder.getStatus(),
                subOrder.getTotalUnits(),
                subOrder.getSubtotalAmount(),
                subOrder.getTrackingNumber(),
                subOrder.getCarrierName(),
                subOrder.getCancellationReason(),
                subOrder.getConfirmedAt(),
                subOrder.getShippedAt(),
                subOrder.getDeliveredAt(),
                subOrder.getCancelledAt(),
                toItemResponses(subOrder.getItems()),
                shipmentPaymentStatus,
                toCodCollectionResponse(collection)
        );
    }

    /**
     * Maps a {@link SellerOrder} to a summary row while omitting buyer email privacy fields.
     */
    public static SellerOrderSummaryResponse toSellerSummaryResponse(SellerOrder subOrder) {
        Order parent = subOrder.getParentOrder();
        ShippingAddress address = parent != null ? parent.getShippingAddress() : null;
        var collection = subOrder.getCodCollection();
        return new SellerOrderSummaryResponse(
                subOrder.getId(),
                subOrder.getSubOrderNumber(),
                parent != null ? parent.getOrderNumber() : null,
                subOrder.getStatus(),
                parent != null ? parent.getPaymentMethod() : null,
                parent != null ? parent.getPaymentStatus() : null,
                parent != null ? parent.getCustomerName() : null,
                address != null ? address.getCity() : null,
                address != null ? address.getState() : null,
                subOrder.getTotalUnits(),
                subOrder.getSubtotalAmount(),
                subOrder.getCommissionRate(),
                subOrder.getCommissionAmount(),
                subOrder.getNetSellerAmount(),
                subOrder.getTrackingNumber(),
                subOrder.getCarrierName(),
                collection != null,
                collection != null ? collection.getAmount() : null,
                collection != null ? collection.getCollectedAt() : null,
                subOrder.getCreatedAt(),
                subOrder.getUpdatedAt()
        );
    }

    /**
     * Maps a {@link SellerOrder} to full fulfilment detail while strictly omitting buyer email.
     */
    public static SellerOrderDetailResponse toSellerDetailResponse(SellerOrder subOrder) {
        Order parent = subOrder.getParentOrder();
        PaymentStatus paymentStatus = parent != null ? parent.getPaymentStatus() : PaymentStatus.PENDING;
        var collection = subOrder.getCodCollection();
        boolean codCollected = collection != null;
        List<OrderStatus> allowedNext = OrderFulfillmentSupport.getAllowedNextStatusesForSeller(
                subOrder.getStatus(),
                paymentStatus
        );
        if (subOrder.getCodCollection() != null
                && parent != null
                && parent.getPaymentMethod() == PaymentMethod.COD) {
            allowedNext = allowedNext.stream().filter(status -> status != OrderStatus.CANCELLED).toList();
        }
        return new SellerOrderDetailResponse(
                subOrder.getId(),
                subOrder.getSubOrderNumber(),
                parent != null ? parent.getOrderNumber() : null,
                subOrder.getStatus(),
                parent != null ? parent.getPaymentMethod() : null,
                paymentStatus,
                parent != null ? parent.getCustomerName() : null,
                parent != null ? parent.getCustomerPhone() : null,
                parent != null ? toAddressResponse(parent.getShippingAddress()) : null,
                subOrder.getTotalUnits(),
                subOrder.getSubtotalAmount(),
                subOrder.getCommissionRate(),
                subOrder.getCommissionAmount(),
                subOrder.getNetSellerAmount(),
                subOrder.getTrackingNumber(),
                subOrder.getCarrierName(),
                subOrder.getCancellationReason(),
                parent != null ? parent.getPaidAt() : null,
                subOrder.getConfirmedAt(),
                subOrder.getShippedAt(),
                subOrder.getDeliveredAt(),
                subOrder.getCancelledAt(),
                subOrder.getCreatedAt(),
                subOrder.getUpdatedAt(),
                toItemResponses(subOrder.getItems()),
                allowedNext,
                OrderFulfillmentSupport.isSellerCancellable(subOrder.getStatus(), paymentStatus) && !codCollected,
                codCollected,
                collection != null ? collection.getAmount() : null,
                collection != null ? collection.getCollectedAt() : null
        );
    }

    private static ShipmentCodCollectionResponse toCodCollectionResponse(
            com.ecommerce.entity.CodCollection collection
    ) {
        return collection == null
                ? null
                : new ShipmentCodCollectionResponse(collection.getAmount(), collection.getCollectedAt());
    }

    private static ShippingAddressResponse toAddressResponse(ShippingAddress addr) {
        return addr == null
                ? null
                : new ShippingAddressResponse(
                        addr.getAddressLine1(),
                        addr.getAddressLine2(),
                        addr.getCity(),
                        addr.getState(),
                        addr.getPostalCode(),
                        addr.getCountry()
                );
    }

    private static List<OrderItemResponse> toItemResponses(List<OrderItem> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        return items.stream()
                .map(OrderMapper::toItemResponse)
                .toList();
    }

    public static OrderItemResponse toItemResponse(OrderItem item) {
        SellerOrder sellerOrder = item.getSellerOrder();
        Long sellerId = item.getSeller() != null
                ? item.getSeller().getId()
                : (item.getProduct() != null && item.getProduct().getSeller() != null
                        ? item.getProduct().getSeller().getId()
                        : null);
        String sellerName = item.getSellerName() != null
                ? item.getSellerName()
                : (item.getProduct() != null && item.getProduct().getSeller() != null
                        ? item.getProduct().getSeller().getShopName()
                        : null);
        return new OrderItemResponse(
                item.getId(),
                item.getProduct() != null ? item.getProduct().getId() : null,
                item.getProductName(),
                item.getProductSku(),
                item.getProductBrand(),
                item.getProductImageUrl(),
                item.getUnitPrice(),
                item.getQuantity(),
                item.getLineSubtotal(),
                sellerId,
                sellerName,
                sellerOrder != null ? sellerOrder.getSubOrderNumber() : null
        );
    }

    public static OrderSummaryResponse toSummaryResponse(Order order) {
        List<SellerOrder> subOrders = safeSubOrders(order);
        return new OrderSummaryResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getStatus(),
                order.getPaymentMethod(),
                order.getPaymentStatus(),
                order.getTotalUnits(),
                order.getTotalAmount(),
                order.getCreatedAt(),
                subOrders.isEmpty() ? 1 : subOrders.size(),
                OrderFulfillmentSupport.buildFulfillmentSummary(subOrders)
        );
    }

    private static List<SellerOrder> safeSubOrders(Order order) {
        if (order == null || order.getSellerOrders() == null) {
            return List.of();
        }
        return order.getSellerOrders();
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
