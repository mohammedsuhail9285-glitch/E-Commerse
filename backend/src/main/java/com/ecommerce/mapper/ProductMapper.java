package com.ecommerce.mapper;

import com.ecommerce.dto.ProductImageResponse;
import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductImage;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Maps between {@link Product} JPA entities and API DTOs.
 */
public final class ProductMapper {

    private ProductMapper() {
    }

    public static ProductResponse toResponse(Product product) {
        List<ProductImage> gallery = product.getImages() == null ? List.of() : product.getImages();
        List<ProductImageResponse> imageResponses;
        String resolvedImageUrl;

        if (!gallery.isEmpty()) {
            List<ProductImage> sorted = gallery.stream()
                    .sorted(Comparator
                            .comparing(ProductImage::getDisplayOrder, Comparator.nullsLast(Integer::compareTo))
                            .thenComparing(ProductImage::getId, Comparator.nullsLast(Long::compareTo)))
                    .toList();
            imageResponses = sorted.stream()
                    .map(img -> new ProductImageResponse(
                            img.getId(),
                            img.getImageUrl(),
                            img.getAltText(),
                            img.getDisplayOrder() == null ? 0 : img.getDisplayOrder(),
                            Boolean.TRUE.equals(img.getPrimaryImage())
                    ))
                    .toList();
            resolvedImageUrl = sorted.stream()
                    .filter(img -> Boolean.TRUE.equals(img.getPrimaryImage()))
                    .map(ProductImage::getImageUrl)
                    .findFirst()
                    .orElse(sorted.get(0).getImageUrl());
        } else {
            resolvedImageUrl = product.getImageUrl();
            imageResponses = (resolvedImageUrl != null && !resolvedImageUrl.isBlank())
                    ? List.of(new ProductImageResponse(null, resolvedImageUrl, product.getName(), 0, true))
                    : List.of();
        }

        return new ProductResponse(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getPrice(),
                product.getCategory(),
                product.getBrand(),
                product.getSku(),
                resolvedImageUrl,
                product.getStockQuantity(),
                product.getActive(),
                product.getCreatedAt(),
                product.getUpdatedAt(),
                imageResponses
        );
    }

    public static void applyRequest(ProductRequest request, Product target, boolean isNew) {
        target.setName(request.name().trim());
        target.setDescription(request.description().trim());
        target.setPrice(request.price());
        target.setCategory(request.category().trim());
        target.setBrand(request.brand().trim());
        target.setSku(normalizeSku(request.sku()));
        if (target.getImages() == null || target.getImages().isEmpty()) {
            target.setImageUrl(normalizeOptionalUrl(request.imageUrl()));
        } else {
            target.syncPrimaryImageUrl();
        }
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
