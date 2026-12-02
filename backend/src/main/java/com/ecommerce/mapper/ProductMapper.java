package com.ecommerce.mapper;

import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.entity.Product;
import java.util.Locale;

/**
 * Maps between {@link Product} JPA entities and API DTOs.
 */
public final class ProductMapper {

    private ProductMapper() {
    }

    public static ProductResponse toResponse(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getPrice(),
                product.getCategory(),
                product.getBrand(),
                product.getSku(),
                product.getImageUrl(),
                product.getStockQuantity(),
                product.getActive(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }

    public static void applyRequest(ProductRequest request, Product target, boolean isNew) {
        target.setName(request.name().trim());
        target.setDescription(request.description().trim());
        target.setPrice(request.price());
        target.setCategory(request.category().trim());
        target.setBrand(request.brand().trim());
        target.setSku(normalizeSku(request.sku()));
        target.setImageUrl(normalizeOptionalUrl(request.imageUrl()));
        target.setStockQuantity(request.stockQuantity());
        if (request.active() != null) {
            target.setActive(request.active());
        } else if (isNew) {
            target.setActive(Boolean.TRUE);
        }
    }

    public static String normalizeSku(String sku) {
        return sku == null ? null : sku.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeOptionalUrl(String imageUrl) {
        if (imageUrl == null) {
            return null;
        }
        String trimmed = imageUrl.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
