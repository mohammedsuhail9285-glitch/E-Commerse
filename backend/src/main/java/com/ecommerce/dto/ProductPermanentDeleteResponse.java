package com.ecommerce.dto;

/**
 * Safe confirmation response returned after permanently removing an unreferenced product.
 */
public record ProductPermanentDeleteResponse(
        boolean deleted,
        Long id,
        String name,
        String sku,
        String message
) {
}
