package com.ecommerce.service;

import com.ecommerce.dto.ProductResponse;
import com.ecommerce.dto.SellerProductResponse;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductImage;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.repository.ProductImageRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.service.ImageStorageGateway.StoredImageResult;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Short transactional persistence operations for product gallery images, kept decoupled from
 * remote Cloudinary HTTP calls so database connections are never held during network uploads.
 */
@Service
public class ProductImagePersistenceService {

    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;

    public ProductImagePersistenceService(
            ProductRepository productRepository,
            ProductImageRepository productImageRepository
    ) {
        this.productRepository = productRepository;
        this.productImageRepository = productImageRepository;
    }

    @Transactional(readOnly = true)
    public ProductSnapshot inspectForUpload(Long productId) {
        return inspectForUploadInternal(productId, null);
    }

    @Transactional(readOnly = true)
    public ProductSnapshot inspectForSellerUpload(Long productId, Long sellerId) {
        requireValidSellerId(sellerId);
        return inspectForUploadInternal(productId, sellerId);
    }

    @Transactional(readOnly = true)
    public void verifyImageOwnership(Long productId, Long imageId) {
        verifyImageOwnershipInternal(productId, imageId, null);
    }

    @Transactional(readOnly = true)
    public void verifySellerImageOwnership(Long productId, Long sellerId, Long imageId) {
        requireValidSellerId(sellerId);
        verifyImageOwnershipInternal(productId, imageId, sellerId);
    }

    @Transactional
    public ProductResponse addUploadedImages(
            Long productId,
            List<StoredImageResult> uploadedResults,
            Integer primaryIndex
    ) {
        Product savedProduct = addUploadedImagesInternal(productId, null, uploadedResults, primaryIndex);
        return ProductMapper.toResponse(savedProduct);
    }

    @Transactional
    public SellerProductResponse addUploadedImagesForSeller(
            Long productId,
            Long sellerId,
            List<StoredImageResult> uploadedResults,
            Integer primaryIndex
    ) {
        requireValidSellerId(sellerId);
        Product savedProduct = addUploadedImagesInternal(productId, sellerId, uploadedResults, primaryIndex);
        return ProductMapper.toSellerResponse(savedProduct);
    }

    @Transactional
    public ReplaceResult replaceImage(Long productId, Long imageId, StoredImageResult replacement) {
        InternalMutation<String> result = replaceImageInternal(productId, null, imageId, replacement);
        return new ReplaceResult(ProductMapper.toResponse(result.product()), result.extra());
    }

    @Transactional
    public SellerReplaceResult replaceImageForSeller(
            Long productId,
            Long sellerId,
            Long imageId,
            StoredImageResult replacement
    ) {
        requireValidSellerId(sellerId);
        InternalMutation<String> result = replaceImageInternal(productId, sellerId, imageId, replacement);
        return new SellerReplaceResult(ProductMapper.toSellerResponse(result.product()), result.extra());
    }

    @Transactional
    public ProductResponse setPrimaryImage(Long productId, Long imageId) {
        Product savedProduct = setPrimaryImageInternal(productId, null, imageId);
        return ProductMapper.toResponse(savedProduct);
    }

    @Transactional
    public SellerProductResponse setPrimaryImageForSeller(Long productId, Long sellerId, Long imageId) {
        requireValidSellerId(sellerId);
        Product savedProduct = setPrimaryImageInternal(productId, sellerId, imageId);
        return ProductMapper.toSellerResponse(savedProduct);
    }

    @Transactional
    public ProductResponse reorderImages(Long productId, List<Long> orderedImageIds) {
        Product savedProduct = reorderImagesInternal(productId, null, orderedImageIds);
        return ProductMapper.toResponse(savedProduct);
    }

    @Transactional
    public SellerProductResponse reorderImagesForSeller(
            Long productId,
            Long sellerId,
            List<Long> orderedImageIds
    ) {
        requireValidSellerId(sellerId);
        Product savedProduct = reorderImagesInternal(productId, sellerId, orderedImageIds);
        return ProductMapper.toSellerResponse(savedProduct);
    }

    @Transactional
    public DeleteResult deleteImage(Long productId, Long imageId) {
        InternalMutation<String> result = deleteImageInternal(productId, null, imageId);
        return new DeleteResult(ProductMapper.toResponse(result.product()), result.extra());
    }

    @Transactional
    public SellerDeleteResult deleteImageForSeller(Long productId, Long sellerId, Long imageId) {
        requireValidSellerId(sellerId);
        InternalMutation<String> result = deleteImageInternal(productId, sellerId, imageId);
        return new SellerDeleteResult(ProductMapper.toSellerResponse(result.product()), result.extra());
    }

    private ProductSnapshot inspectForUploadInternal(Long productId, Long expectedSellerId) {
        Product product = findProductOrThrow(productId, expectedSellerId);
        List<ProductImage> gallery = productImageRepository.findByProductIdOrderByDisplayOrderAscIdAsc(productId);
        int effectiveCount = gallery.size();
        if (gallery.isEmpty() && product.getImageUrl() != null && !product.getImageUrl().isBlank()) {
            effectiveCount = 1;
        }
        return new ProductSnapshot(product.getId(), product.getName(), effectiveCount);
    }

    private void verifyImageOwnershipInternal(Long productId, Long imageId, Long expectedSellerId) {
        findProductOrThrow(productId, expectedSellerId);
        if (productImageRepository.findByIdAndProductId(imageId, productId).isEmpty()) {
            throw new ResourceNotFoundException(
                    "Image not found with id " + imageId + " for product id " + productId + "."
            );
        }
    }

    private Product addUploadedImagesInternal(
            Long productId,
            Long expectedSellerId,
            List<StoredImageResult> uploadedResults,
            Integer primaryIndex
    ) {
        Product product = findProductForUpdateOrThrow(productId, expectedSellerId);
        List<ProductImage> gallery = new ArrayList<>(
                productImageRepository.findByProductIdOrderByDisplayOrderAscIdAsc(productId)
        );

        // Preserve any legacy product.imageUrl in gallery before appending new cloud uploads
        if (gallery.isEmpty() && product.getImageUrl() != null && !product.getImageUrl().isBlank()) {
            ProductImage legacy = new ProductImage();
            legacy.setProduct(product);
            legacy.setImageUrl(product.getImageUrl());
            legacy.setStoragePublicId(null);
            legacy.setAltText(product.getName());
            legacy.setDisplayOrder(0);
            legacy.setPrimaryImage(Boolean.TRUE);
            gallery.add(productImageRepository.save(legacy));
        }

        boolean hadExistingPrimary = gallery.stream().anyMatch(img -> Boolean.TRUE.equals(img.getPrimaryImage()));
        int nextOrder = gallery.size();

        if (primaryIndex != null) {
            for (ProductImage existing : gallery) {
                existing.setPrimaryImage(Boolean.FALSE);
            }
        }

        for (int i = 0; i < uploadedResults.size(); i++) {
            StoredImageResult upload = uploadedResults.get(i);
            ProductImage image = new ProductImage();
            image.setProduct(product);
            image.setImageUrl(upload.url());
            image.setStoragePublicId(upload.storagePublicId());
            image.setAltText(product.getName());
            image.setDisplayOrder(nextOrder + i);

            boolean isPrimary = primaryIndex != null
                    ? i == primaryIndex
                    : (!hadExistingPrimary && i == 0);
            image.setPrimaryImage(isPrimary);
            gallery.add(image);
        }

        List<ProductImage> savedGallery = productImageRepository.saveAll(gallery);
        return saveUpdatedGallery(product, savedGallery, expectedSellerId);
    }

    private InternalMutation<String> replaceImageInternal(
            Long productId,
            Long expectedSellerId,
            Long imageId,
            StoredImageResult replacement
    ) {
        Product product = findProductForUpdateOrThrow(productId, expectedSellerId);
        ProductImage target = productImageRepository.findByIdAndProductId(imageId, productId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Image not found with id " + imageId + " for product id " + productId + "."
                ));

        String oldPublicId = target.getStoragePublicId();
        target.setImageUrl(replacement.url());
        target.setStoragePublicId(replacement.storagePublicId());
        if (target.getAltText() == null || target.getAltText().isBlank()) {
            target.setAltText(product.getName());
        }
        productImageRepository.save(target);

        List<ProductImage> gallery = productImageRepository.findByProductIdOrderByDisplayOrderAscIdAsc(productId);
        Product savedProduct = saveUpdatedGallery(product, gallery, expectedSellerId);
        return new InternalMutation<>(savedProduct, oldPublicId);
    }

    private Product setPrimaryImageInternal(Long productId, Long expectedSellerId, Long imageId) {
        Product product = findProductForUpdateOrThrow(productId, expectedSellerId);
        List<ProductImage> gallery = productImageRepository.findByProductIdOrderByDisplayOrderAscIdAsc(productId);
        boolean found = false;
        for (ProductImage image : gallery) {
            boolean match = image.getId().equals(imageId);
            if (match) {
                found = true;
            }
            image.setPrimaryImage(match);
        }
        if (!found) {
            throw new ResourceNotFoundException(
                    "Image not found with id " + imageId + " for product id " + productId + "."
            );
        }
        List<ProductImage> savedGallery = productImageRepository.saveAll(gallery);
        return saveUpdatedGallery(product, savedGallery, expectedSellerId);
    }

    private Product reorderImagesInternal(
            Long productId,
            Long expectedSellerId,
            List<Long> orderedImageIds
    ) {
        Product product = findProductForUpdateOrThrow(productId, expectedSellerId);
        List<ProductImage> gallery = productImageRepository.findByProductIdOrderByDisplayOrderAscIdAsc(productId);
        if (gallery.isEmpty()) {
            throw new BadRequestException("This product has no gallery images to reorder.");
        }

        Set<Long> uniqueIds = new HashSet<>(orderedImageIds);
        if (uniqueIds.size() != orderedImageIds.size()) {
            throw new BadRequestException("Image order list must not contain duplicate IDs.");
        }
        if (uniqueIds.size() != gallery.size()) {
            throw new BadRequestException("Image order list must include every image belonging to this product.");
        }

        Map<Long, ProductImage> byId = new HashMap<>();
        for (ProductImage image : gallery) {
            byId.put(image.getId(), image);
        }

        List<ProductImage> reordered = new ArrayList<>(gallery.size());
        for (int index = 0; index < orderedImageIds.size(); index++) {
            Long id = orderedImageIds.get(index);
            ProductImage image = byId.get(id);
            if (image == null) {
                throw new BadRequestException("Image ID " + id + " does not belong to product id " + productId + ".");
            }
            image.setDisplayOrder(index);
            reordered.add(image);
        }

        List<ProductImage> savedGallery = productImageRepository.saveAll(reordered);
        return saveUpdatedGallery(product, savedGallery, expectedSellerId);
    }

    private InternalMutation<String> deleteImageInternal(
            Long productId,
            Long expectedSellerId,
            Long imageId
    ) {
        Product product = findProductForUpdateOrThrow(productId, expectedSellerId);
        List<ProductImage> gallery = new ArrayList<>(
                productImageRepository.findByProductIdOrderByDisplayOrderAscIdAsc(productId)
        );

        ProductImage removed = null;
        for (ProductImage image : gallery) {
            if (image.getId().equals(imageId)) {
                removed = image;
                break;
            }
        }
        if (removed == null) {
            throw new ResourceNotFoundException(
                    "Image not found with id " + imageId + " for product id " + productId + "."
            );
        }

        String removedPublicId = removed.getStoragePublicId();
        boolean removedWasPrimary = Boolean.TRUE.equals(removed.getPrimaryImage());
        gallery.remove(removed);

        // Detach from Product collection before deleting explicitly
        product.getImages().clear();
        productImageRepository.delete(removed);
        productImageRepository.flush();

        gallery.sort(Comparator
                .comparing(ProductImage::getDisplayOrder, Comparator.nullsLast(Integer::compareTo))
                .thenComparing(ProductImage::getId, Comparator.nullsLast(Long::compareTo)));

        for (int i = 0; i < gallery.size(); i++) {
            gallery.get(i).setDisplayOrder(i);
            if (removedWasPrimary) {
                gallery.get(i).setPrimaryImage(i == 0);
            }
        }

        List<ProductImage> savedGallery = gallery.isEmpty()
                ? List.of()
                : productImageRepository.saveAll(gallery);
        Product savedProduct = saveUpdatedGallery(product, savedGallery, expectedSellerId);
        return new InternalMutation<>(savedProduct, removedPublicId);
    }

    private Product saveUpdatedGallery(
            Product product,
            List<ProductImage> savedGallery,
            Long expectedSellerId
    ) {
        product.replaceImages(savedGallery);
        // Any seller mutation to primary or gallery images requires admin re-review
        if (expectedSellerId != null) {
            product.markPendingReview(Instant.now());
        }
        return productRepository.save(product);
    }

    private Product findProductOrThrow(Long productId, Long expectedSellerId) {
        validatePositiveProductId(productId);
        if (expectedSellerId != null) {
            return productRepository.findByIdAndSellerId(productId, expectedSellerId)
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + productId));
        }
        return productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + productId));
    }

    private Product findProductForUpdateOrThrow(Long productId, Long expectedSellerId) {
        validatePositiveProductId(productId);
        if (expectedSellerId != null) {
            return productRepository.findByIdAndSellerIdForUpdate(productId, expectedSellerId)
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + productId));
        }
        return productRepository.findByIdForUpdate(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + productId));
    }

    private static void validatePositiveProductId(Long productId) {
        if (productId == null || productId <= 0) {
            throw new BadRequestException("Product ID must be a positive number.");
        }
    }

    private static void requireValidSellerId(Long sellerId) {
        if (sellerId == null || sellerId <= 0) {
            throw new BadRequestException("Authenticated seller ID is required.");
        }
    }

    private record InternalMutation<T>(Product product, T extra) {
    }

    public record ProductSnapshot(Long productId, String productName, int existingImageCount) {
    }

    public record ReplaceResult(ProductResponse product, String replacedPublicId) {
    }

    public record DeleteResult(ProductResponse product, String deletedPublicId) {
    }

    public record SellerReplaceResult(SellerProductResponse product, String replacedPublicId) {
    }

    public record SellerDeleteResult(SellerProductResponse product, String deletedPublicId) {
    }
}
