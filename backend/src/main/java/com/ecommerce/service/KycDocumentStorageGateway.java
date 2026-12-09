package com.ecommerce.service;

/**
 * Storage-provider abstraction for private seller KYC documents so files are never
 * exposed via unauthenticated public CDN URLs.
 */
public interface KycDocumentStorageGateway {

    boolean isConfigured();

    StoredPrivateDocument uploadPrivateDocument(
            byte[] content,
            String originalFilename,
            String contentType,
            Long sellerId
    );

    byte[] downloadPrivateDocument(
            String storagePublicId,
            String storageResourceType,
            String contentType
    );

    void deletePrivateDocument(String storagePublicId, String storageResourceType);

    record StoredPrivateDocument(
            String storagePublicId,
            String storageResourceType,
            Long byteSize
    ) {
    }
}
