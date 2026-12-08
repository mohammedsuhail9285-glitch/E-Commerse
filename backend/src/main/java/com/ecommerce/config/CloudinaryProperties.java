package com.ecommerce.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Externalized configuration for Cloudinary cloud image storage and upload constraints.
 */
@Component
public class CloudinaryProperties {

    private static final long DEFAULT_MAX_FILE_SIZE_BYTES = 5L * 1024L * 1024L;
    private static final int DEFAULT_MAX_IMAGES_PER_PRODUCT = 10;

    private final String cloudName;
    private final String apiKey;
    private final String apiSecret;
    private final String folder;
    private final long maxFileSizeBytes;
    private final int maxImagesPerProduct;

    public CloudinaryProperties(
            String cloudName,
            String apiKey,
            String apiSecret,
            String folder
    ) {
        this(cloudName, apiKey, apiSecret, folder, DEFAULT_MAX_FILE_SIZE_BYTES, DEFAULT_MAX_IMAGES_PER_PRODUCT);
    }

    @Autowired
    public CloudinaryProperties(
            @Value("${app.storage.cloudinary.cloud-name:}") String cloudName,
            @Value("${app.storage.cloudinary.api-key:}") String apiKey,
            @Value("${app.storage.cloudinary.api-secret:}") String apiSecret,
            @Value("${app.storage.cloudinary.folder:shopsphere/products}") String folder,
            @Value("${app.product-images.max-file-size-bytes:5242880}") long maxFileSizeBytes,
            @Value("${app.product-images.max-images-per-product:10}") int maxImagesPerProduct
    ) {
        this.cloudName = trimToEmpty(cloudName);
        this.apiKey = trimToEmpty(apiKey);
        this.apiSecret = trimToEmpty(apiSecret);
        this.folder = normalizeFolder(folder);
        this.maxFileSizeBytes = Math.max(1024L, maxFileSizeBytes);
        this.maxImagesPerProduct = Math.max(1, maxImagesPerProduct);
    }

    public boolean isConfigured() {
        return !cloudName.isEmpty() && !apiKey.isEmpty() && !apiSecret.isEmpty();
    }

    public String getCloudName() {
        return cloudName;
    }

    public String getApiKey() {
        return apiKey;
    }

    public String getApiSecret() {
        return apiSecret;
    }

    public String getFolder() {
        return folder;
    }

    public long getMaxFileSizeBytes() {
        return maxFileSizeBytes;
    }

    public int getMaxImagesPerProduct() {
        return maxImagesPerProduct;
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private static String normalizeFolder(String folder) {
        String trimmed = trimToEmpty(folder);
        while (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1);
        }
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed.isEmpty() ? "shopsphere/products" : trimmed;
    }
}
