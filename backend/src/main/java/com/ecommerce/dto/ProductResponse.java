package com.ecommerce.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Public API response representation of a product.
 */
public record ProductResponse(
        Long id,
        String name,
        String description,
        BigDecimal price,
        String category,
        String brand,
        String sku,
        String imageUrl,
        Integer stockQuantity,
        Boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
