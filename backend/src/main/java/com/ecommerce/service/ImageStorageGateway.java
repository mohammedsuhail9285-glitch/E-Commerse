package com.ecommerce.service;

/**
 * Storage-provider abstraction for product images so cloud providers can be swapped
 * without modifying product domain or controller code.
 */
public interface ImageStorageGateway {

    boolean isConfigured();

    StoredImageResult uploadProductImage(
            byte[] content,
            String originalFilename,
            String contentType,
            Long productId
    );

    void deleteImage(String storagePublicId);

    record StoredImageResult(
            String url,
            String storagePublicId,
            String format,
            Integer width,
            Integer height,
            Long byteSize
    ) {
    }
}
