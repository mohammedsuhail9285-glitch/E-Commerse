package com.ecommerce.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Public API response representation of a product with safe seller storefront attribution.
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
        Instant updatedAt,
        List<ProductImageResponse> images,
        Long sellerId,
        String sellerName,
        String sellerSlug
) {
    public ProductResponse(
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
        this(
                id,
                name,
                description,
                price,
                category,
                brand,
                sku,
                imageUrl,
                stockQuantity,
                active,
                createdAt,
                updatedAt,
                (imageUrl != null && !imageUrl.isBlank())
                        ? List.of(new ProductImageResponse(null, imageUrl, name, 0, true))
                        : List.of(),
                null,
                null,
                null
        );
    }

    public ProductResponse(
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
            Instant updatedAt,
            List<ProductImageResponse> images
    ) {
        this(
                id,
                name,
                description,
                price,
                category,
                brand,
                sku,
                imageUrl,
                stockQuantity,
                active,
                createdAt,
                updatedAt,
                images,
                null,
                null,
                null
        );
    }

    public ProductResponse {
        images = images == null ? List.of() : List.copyOf(images);
    }
}
