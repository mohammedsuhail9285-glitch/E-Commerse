package com.ecommerce.service;

import com.cloudinary.Cloudinary;
import com.ecommerce.config.CloudinaryProperties;
import com.ecommerce.exception.ImageStorageException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Official Cloudinary SDK adapter for private seller KYC document storage and
 * backend-authorized retrieval using {@code type = "private"} assets.
 */
@Service
public class CloudinaryKycDocumentStorageGateway implements KycDocumentStorageGateway {

    private static final Logger log = LoggerFactory.getLogger(CloudinaryKycDocumentStorageGateway.class);
    private static final long SIGNED_DOWNLOAD_TTL_SECONDS = 120L;

    private final CloudinaryProperties properties;
    private final Cloudinary cloudinary;
    private volatile HttpClient httpClient;

    @Autowired
    public CloudinaryKycDocumentStorageGateway(CloudinaryProperties properties) {
        this(
                properties,
                properties.isConfigured() ? buildClient(properties) : null,
                null
        );
    }

    CloudinaryKycDocumentStorageGateway(
            CloudinaryProperties properties,
            Cloudinary cloudinary,
            HttpClient httpClient
    ) {
        this.properties = properties;
        this.cloudinary = cloudinary;
        this.httpClient = httpClient;
    }

    @Override
    public boolean isConfigured() {
        return cloudinary != null && properties.isConfigured();
    }

    @Override
    @SuppressWarnings("rawtypes")
    public StoredPrivateDocument uploadPrivateDocument(
            byte[] content,
            String originalFilename,
            String contentType,
            Long sellerId
    ) {
        ensureConfigured();

        String resourceType = resolveResourceType(contentType);
        String folderPath = sellerId != null
                ? properties.getKycFolder() + "/seller-" + sellerId
                : properties.getKycFolder();

        Map<String, Object> options = new HashMap<>(Map.of(
                "folder", folderPath,
                "resource_type", resourceType,
                "type", "private",
                "use_filename", false,
                "unique_filename", !"raw".equals(resourceType),
                "overwrite", false
        ));
        if ("raw".equals(resourceType)) {
            // Cloudinary raw assets carry extension inside public_id rather than separate format metadata.
            options.put("public_id", "kyc-" + UUID.randomUUID() + ".pdf");
        }

        try {
            Map result = cloudinary.uploader().upload(content, options);
            String publicId = asString(result.get("public_id"));
            if (publicId == null || publicId.isBlank()) {
                throw new ImageStorageException(
                        "Cloud storage returned an incomplete KYC upload response.",
                        HttpStatus.BAD_GATEWAY
                );
            }
            Long uploadedBytes = asLong(result.get("bytes"));
            return new StoredPrivateDocument(
                    publicId,
                    resourceType,
                    uploadedBytes != null ? uploadedBytes : (long) content.length
            );
        } catch (ImageStorageException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            log.error("Private KYC document upload failed for seller id={}: {}", sellerId, ex.getMessage());
            throw new ImageStorageException(
                    "Failed to upload KYC document to private storage. Please try again later.",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        }
    }

    @Override
    public byte[] downloadPrivateDocument(
            String storagePublicId,
            String storageResourceType,
            String contentType
    ) {
        ensureConfigured();
        if (storagePublicId == null || storagePublicId.isBlank()) {
            throw new ImageStorageException("Private KYC document identifier is missing.", HttpStatus.BAD_GATEWAY);
        }

        String resourceType = normalizeResourceType(storageResourceType, contentType);
        String format = resolveFormatForPrivateDownload(contentType, resourceType);
        long expiresAtEpoch = Instant.now().getEpochSecond() + SIGNED_DOWNLOAD_TTL_SECONDS;

        String signedUrl;
        try {
            Map<String, Object> options = new HashMap<>(Map.of(
                    "resource_type", resourceType,
                    "type", "private",
                    "attachment", false,
                    "expires_at", expiresAtEpoch
            ));
            signedUrl = cloudinary.privateDownload(storagePublicId, format, options);
        } catch (Exception ex) {
            log.error("Failed to generate private download signature for KYC asset: {}", ex.getMessage());
            throw new ImageStorageException(
                    "Unable to retrieve private KYC document from cloud storage.",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        }

        if (signedUrl == null || !signedUrl.startsWith("https://")) {
            throw new ImageStorageException(
                    "Invalid signed download location returned by private cloud storage.",
                    HttpStatus.BAD_GATEWAY
            );
        }

        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(signedUrl))
                    .timeout(Duration.ofSeconds(15))
                    .GET()
                    .build();
            HttpResponse<byte[]> response = resolveHttpClient()
                    .send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() < 200 || response.statusCode() >= 300 || response.body() == null) {
                throw new ImageStorageException(
                        "Private cloud storage denied or could not locate the requested KYC document.",
                        HttpStatus.BAD_GATEWAY
                );
            }
            return response.body();
        } catch (ImageStorageException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ImageStorageException(
                    "Interrupted while downloading private KYC document.",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        } catch (IOException | RuntimeException ex) {
            log.error("Failed to fetch private KYC document from cloud storage: {}", ex.getMessage());
            throw new ImageStorageException(
                    "Unable to fetch private KYC document from cloud storage.",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        }
    }

    @Override
    @SuppressWarnings("rawtypes")
    public void deletePrivateDocument(String storagePublicId, String storageResourceType) {
        if (storagePublicId == null || storagePublicId.isBlank()) {
            return;
        }
        if (!isConfigured()) {
            log.warn("Skipped private KYC asset deletion because Cloudinary is not configured.");
            return;
        }

        String resourceType = normalizeResourceType(storageResourceType, null);
        try {
            Map result = cloudinary.uploader().destroy(
                    storagePublicId,
                    new HashMap<>(Map.of(
                            "resource_type", resourceType,
                            "type", "private",
                            "invalidate", true
                    ))
            );
            String outcome = asString(result.get("result"));
            if (!"ok".equalsIgnoreCase(outcome) && !"not found".equalsIgnoreCase(outcome)) {
                throw new ImageStorageException(
                        "Cloud storage rejected private KYC document deletion.",
                        HttpStatus.BAD_GATEWAY
                );
            }
        } catch (ImageStorageException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            log.error("Failed to delete private KYC asset from cloud storage: {}", ex.getMessage());
            throw new ImageStorageException(
                    "Failed to delete private KYC document from cloud storage.",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        }
    }

    private HttpClient resolveHttpClient() {
        HttpClient existing = this.httpClient;
        if (existing != null) {
            return existing;
        }
        synchronized (this) {
            if (this.httpClient == null) {
                this.httpClient = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(10))
                        .followRedirects(HttpClient.Redirect.NORMAL)
                        .build();
            }
            return this.httpClient;
        }
    }

    private void ensureConfigured() {
        if (!isConfigured()) {
            throw new ImageStorageException(
                    "Private cloud storage is not configured. Configure CLOUDINARY_CLOUD_NAME, CLOUDINARY_API_KEY, and CLOUDINARY_API_SECRET on the backend.",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    private static String resolveResourceType(String contentType) {
        return "application/pdf".equalsIgnoreCase(contentType) ? "raw" : "image";
    }

    private static String normalizeResourceType(String storageResourceType, String contentType) {
        if ("raw".equalsIgnoreCase(storageResourceType) || "image".equalsIgnoreCase(storageResourceType)) {
            return storageResourceType.toLowerCase();
        }
        return resolveResourceType(contentType);
    }

    static String resolveFormatForPrivateDownload(String contentType, String resourceType) {
        if ("raw".equalsIgnoreCase(resourceType)) {
            // Raw private PDF public_id retains the extension; empty format is cleared by SDK before signing.
            return "";
        }
        if ("image/png".equalsIgnoreCase(contentType)) {
            return "png";
        }
        if ("image/webp".equalsIgnoreCase(contentType)) {
            return "webp";
        }
        return "jpg";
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

    private static Long asLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }
}

