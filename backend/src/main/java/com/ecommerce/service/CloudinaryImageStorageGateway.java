package com.ecommerce.service;

import com.cloudinary.Cloudinary;
import com.ecommerce.config.CloudinaryProperties;
import com.ecommerce.exception.ImageStorageException;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Official Cloudinary SDK adapter for server-side authenticated image uploads and asset deletion.
 */
@Service
public class CloudinaryImageStorageGateway implements ImageStorageGateway {

    private static final Logger log = LoggerFactory.getLogger(CloudinaryImageStorageGateway.class);

    private final CloudinaryProperties properties;
    private final Cloudinary cloudinary;

    @Autowired
    public CloudinaryImageStorageGateway(CloudinaryProperties properties) {
        this(properties, properties.isConfigured() ? buildClient(properties) : null);
    }

    CloudinaryImageStorageGateway(CloudinaryProperties properties, Cloudinary cloudinary) {
        this.properties = properties;
        this.cloudinary = cloudinary;
    }

    @Override
    public boolean isConfigured() {
        return cloudinary != null && properties.isConfigured();
    }

    @Override
    @SuppressWarnings("rawtypes")
    public StoredImageResult uploadProductImage(
            byte[] content,
            String originalFilename,
            String contentType,
            Long productId
    ) {
        if (!isConfigured()) {
            throw new ImageStorageException(
                    "Cloud image storage is not configured. Configure CLOUDINARY_CLOUD_NAME, CLOUDINARY_API_KEY, and CLOUDINARY_API_SECRET on the backend.",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }

        String folderPath = productId != null
                ? properties.getFolder() + "/product-" + productId
                : properties.getFolder();

        Map<String, Object> options = new HashMap<>(Map.of(
                "folder", folderPath,
                "resource_type", "image",
                "use_filename", true,
                "unique_filename", true,
                "overwrite", false
        ));

        try {
            Map result = cloudinary.uploader().upload(content, options);
            String secureUrl = asString(result.get("secure_url"));
            String publicId = asString(result.get("public_id"));
            if (secureUrl == null || !secureUrl.startsWith("https://") || publicId == null || publicId.isBlank()) {
                throw new ImageStorageException(
                        "Cloud image storage returned an incomplete upload response.",
                        HttpStatus.BAD_GATEWAY
                );
            }
            return new StoredImageResult(
                    secureUrl,
                    publicId,
                    asString(result.get("format")),
                    asInteger(result.get("width")),
                    asInteger(result.get("height")),
                    asLong(result.get("bytes"))
            );
        } catch (ImageStorageException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            log.error("Cloudinary image upload failed for product id={}: {}", productId, ex.getMessage());
            throw new ImageStorageException(
                    "Failed to upload image to cloud storage. Please try again later.",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        }
    }

    @Override
    @SuppressWarnings("rawtypes")
    public void deleteImage(String storagePublicId) {
        if (storagePublicId == null || storagePublicId.isBlank()) {
            return;
        }
        if (!isConfigured()) {
            log.warn("Skipped cloud asset deletion for publicId={} because Cloudinary is not configured.", storagePublicId);
            return;
        }

        try {
            Map result = cloudinary.uploader().destroy(
                    storagePublicId,
                    new HashMap<>(Map.of("resource_type", "image", "invalidate", true))
            );
            String outcome = asString(result.get("result"));
            if (!"ok".equalsIgnoreCase(outcome) && !"not found".equalsIgnoreCase(outcome)) {
                throw new ImageStorageException(
                        "Cloud image storage rejected asset deletion.",
                        HttpStatus.BAD_GATEWAY
                );
            }
        } catch (ImageStorageException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            log.error("Cloudinary image deletion failed for publicId={}: {}", storagePublicId, ex.getMessage());
            throw new ImageStorageException(
                    "Failed to delete image asset from cloud storage.",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        }
    }

    private static Cloudinary buildClient(CloudinaryProperties props) {
        return new Cloudinary(new HashMap<>(Map.of(
                "cloud_name", props.getCloudName(),
                "api_key", props.getApiKey(),
                "api_secret", props.getApiSecret(),
                "secure", true
        )));
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }

    private static Integer asInteger(Object value) {
        return value instanceof Number number ? number.intValue() : null;
    }

    private static Long asLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }
}
