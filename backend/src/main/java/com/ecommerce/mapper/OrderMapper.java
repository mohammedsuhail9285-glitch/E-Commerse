package com.ecommerce.mapper;

import com.ecommerce.dto.AdminOrderDetailResponse;
import com.ecommerce.dto.AdminOrderSummaryResponse;
import com.ecommerce.dto.OrderItemResponse;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.OrderSummaryResponse;
import com.ecommerce.dto.ShippingAddressRequest;
import com.ecommerce.dto.ShippingAddressResponse;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.ShippingAddress;
import java.util.List;

/**
 * Maps between {@link Order} / {@link OrderItem} JPA entities and order API DTOs.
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
        List<OrderItemResponse> itemResponses = toItemResponses(order);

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
                order.getUpdatedAt()
        );
    }

    public static AdminOrderSummaryResponse toAdminSummaryResponse(Order order) {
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
                order.getUpdatedAt()
        );
    }

    public static AdminOrderDetailResponse toAdminDetailResponse(
            Order order,
            List<OrderStatus> allowedNextStatuses
    ) {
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
                toItemResponses(order),
                order.getPaidAt(),
                order.getPaymentExpiresAt(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                allowedNextStatuses
        );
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

    private static List<OrderItemResponse> toItemResponses(Order order) {
        return order.getItems().stream()
                .map(OrderMapper::toItemResponse)
                .toList();
    }

    public static OrderItemResponse toItemResponse(OrderItem item) {
        return new OrderItemResponse(
                item.getId(),
                item.getProduct() != null ? item.getProduct().getId() : null,
                item.getProductName(),
                item.getProductSku(),
                item.getProductBrand(),
                item.getProductImageUrl(),
                item.getUnitPrice(),
                item.getQuantity(),
                item.getLineSubtotal()
        );
    }

    public static OrderSummaryResponse toSummaryResponse(Order order) {
        return new OrderSummaryResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getStatus(),
                order.getPaymentMethod(),
                order.getPaymentStatus(),
                order.getTotalUnits(),
                order.getTotalAmount(),
                order.getCreatedAt()
        );
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
