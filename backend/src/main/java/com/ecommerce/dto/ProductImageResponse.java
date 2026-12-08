package com.ecommerce.dto;

/**
 * Public API metadata for a product gallery image (excludes internal storage keys).
 */
public record ProductImageResponse(
        Long id,
        String imageUrl,
        String altText,
        int displayOrder,
        boolean primary
) {
}
