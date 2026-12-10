package com.ecommerce.dto;

import java.math.BigDecimal;

/**
 * Snapshot line-item details returned in an order response.
 */
public record OrderItemResponse(
        Long id,
        Long productId,
        String productName,
        String productSku,
        String productBrand,
        String productImageUrl,
        BigDecimal unitPrice,
        Integer quantity,
        BigDecimal lineSubtotal,
        Long sellerId,
        String sellerName,
        String subOrderNumber
) {
    public OrderItemResponse(
            Long id,
            Long productId,
            String productName,
            String productSku,
            String productBrand,
            String productImageUrl,
            BigDecimal unitPrice,
            Integer quantity,
            BigDecimal lineSubtotal
    ) {
        this(
                id,
                productId,
                productName,
                productSku,
                productBrand,
                productImageUrl,
                unitPrice,
                quantity,
                lineSubtotal,
                null,
                null,
                null
        );
    }
}
