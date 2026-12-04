package com.ecommerce.mapper;

import com.ecommerce.dto.OrderItemResponse;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.OrderSummaryResponse;
import com.ecommerce.dto.ShippingAddressRequest;
import com.ecommerce.dto.ShippingAddressResponse;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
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
        ShippingAddress addr = order.getShippingAddress();
        ShippingAddressResponse addressResponse = addr == null
                ? null
                : new ShippingAddressResponse(
                        addr.getAddressLine1(),
                        addr.getAddressLine2(),
                        addr.getCity(),
                        addr.getState(),
                        addr.getPostalCode(),
                        addr.getCountry()
                );

        List<OrderItemResponse> itemResponses = order.getItems().stream()
                .map(OrderMapper::toItemResponse)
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
                order.getUpdatedAt()
        );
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
