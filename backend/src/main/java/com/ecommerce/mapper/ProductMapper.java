package com.ecommerce.mapper;

import com.ecommerce.dto.ProductImageResponse;
import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.dto.SellerProductResponse;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductImage;
import com.ecommerce.entity.Seller;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Maps between {@link Product} JPA entities and public, seller, and admin API DTOs.
 */
public final class ProductMapper {

    private ProductMapper() {
    }

    public static ProductResponse toResponse(Product product) {
        return toResponse(product, BigDecimal.ZERO, 0);
    }

    public static ProductResponse toResponse(Product product, BigDecimal averageRating, long reviewCount) {
        ResolvedGallery gallery = resolveGallery(product);
        Seller seller = product.getSeller();
        return new ProductResponse(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getPrice(),
                product.getCategory(),
                product.getBrand(),
                product.getSku(),
                gallery.primaryUrl(),
                product.getStockQuantity(),
                product.getActive(),
                product.getCreatedAt(),
                product.getUpdatedAt(),
                gallery.images(),
                seller != null ? seller.getId() : null,
                seller != null ? seller.getShopName() : null,
                seller != null ? seller.getSlug() : null,
                averageRating,
                reviewCount
        );
    }

    public static SellerProductResponse toSellerResponse(Product product) {
        ResolvedGallery gallery = resolveGallery(product);
        Seller seller = product.getSeller();
        return new SellerProductResponse(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getPrice(),
                product.getCategory(),
                product.getBrand(),
                product.getSku(),
                gallery.primaryUrl(),
                product.getStockQuantity(),
                product.getActive(),
                product.getApprovalStatus(),
                product.getModerationReason(),
                product.getSubmittedForReviewAt(),
                product.getModeratedAt(),
                seller != null ? seller.getId() : null,
                seller != null ? seller.getShopName() : null,
                seller != null ? seller.getSlug() : null,
                seller != null ? seller.getHouseSeller() : null,
                seller != null ? seller.getApprovalStatus() : null,
                seller != null ? seller.getActive() : null,
                product.getCreatedAt(),
                product.getUpdatedAt(),
                gallery.images()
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

    public static String normalizeOptionalUrl(String imageUrl) {
        if (imageUrl == null) {
            return null;
        }
        String trimmed = imageUrl.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static ResolvedGallery resolveGallery(Product product) {
        List<ProductImage> gallery = product.getImages() == null ? List.of() : product.getImages();
        if (!gallery.isEmpty()) {
            List<ProductImage> sorted = gallery.stream()
                    .sorted(Comparator
                            .comparing(ProductImage::getDisplayOrder, Comparator.nullsLast(Integer::compareTo))
                            .thenComparing(ProductImage::getId, Comparator.nullsLast(Long::compareTo)))
                    .toList();
            List<ProductImageResponse> imageResponses = sorted.stream()
                    .map(img -> new ProductImageResponse(
                            img.getId(),
                            img.getImageUrl(),
                            img.getAltText(),
                            img.getDisplayOrder() == null ? 0 : img.getDisplayOrder(),
                            Boolean.TRUE.equals(img.getPrimaryImage())
                    ))
                    .toList();
            String resolvedImageUrl = sorted.stream()
                    .filter(img -> Boolean.TRUE.equals(img.getPrimaryImage()))
                    .map(ProductImage::getImageUrl)
                    .findFirst()
                    .orElse(sorted.get(0).getImageUrl());
            return new ResolvedGallery(resolvedImageUrl, imageResponses);
        }

        String fallbackUrl = product.getImageUrl();
        List<ProductImageResponse> fallbackImages = (fallbackUrl != null && !fallbackUrl.isBlank())
                ? List.of(new ProductImageResponse(null, fallbackUrl, product.getName(), 0, true))
                : List.of();
        return new ResolvedGallery(fallbackUrl, fallbackImages);
    }

    private record ResolvedGallery(String primaryUrl, List<ProductImageResponse> images) {
    }
}
