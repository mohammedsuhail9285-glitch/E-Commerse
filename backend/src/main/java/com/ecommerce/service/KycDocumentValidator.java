package com.ecommerce.service;

import com.ecommerce.config.CloudinaryProperties;
import com.ecommerce.exception.BadRequestException;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Validates seller KYC document uploads by verifying size bounds, declared MIME type,
 * filename extension, and authentic binary signatures (JPEG, PNG, WebP, and PDF).
 */
@Component
public class KycDocumentValidator {

    private static final Set<String> SUPPORTED_MIME_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp",
            "application/pdf"
    );

    private static final Map<String, String> EXTENSION_TO_MIME = Map.of(
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "webp", "image/webp",
            "pdf", "application/pdf"
    );

    private final long maxFileSizeBytes;

    @Autowired
    public KycDocumentValidator(CloudinaryProperties properties) {
        this(properties.getKycMaxFileSizeBytes());
    }

    public KycDocumentValidator(long maxFileSizeBytes) {
        this.maxFileSizeBytes = Math.max(1024L, maxFileSizeBytes);
    }

    public ValidatedKycDocument validate(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new BadRequestException("KYC document file must not be empty.");
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new BadRequestException(
                    "KYC document exceeds the maximum allowed size of " + formatSizeLimit(maxFileSizeBytes) + "."
            );
        }

        String declaredMime = normalizeContentType(file.getContentType());
        if (declaredMime == null || !SUPPORTED_MIME_TYPES.contains(declaredMime)) {
            throw new BadRequestException(
                    "Unsupported KYC document format. Only JPEG, PNG, WebP, and PDF files are allowed."
            );
        }

        String originalFilename = sanitizeFilename(file.getOriginalFilename(), declaredMime);
        String extensionMime = extractExtensionMime(originalFilename);
        if (extensionMime != null && !extensionMime.equals(declaredMime)) {
            throw new BadRequestException("KYC file extension does not match its content type.");
        }

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException("Unable to read uploaded KYC document.");
        }

        if (content.length == 0) {
            throw new BadRequestException("KYC document file must not be empty.");
        }
        if (content.length > maxFileSizeBytes) {
            throw new BadRequestException(
                    "KYC document exceeds the maximum allowed size of " + formatSizeLimit(maxFileSizeBytes) + "."
            );
        }

        String detectedMime = detectSignatureMime(content);
        if (detectedMime == null || !detectedMime.equals(declaredMime)) {
            throw new BadRequestException(
                    "Invalid or corrupted KYC file signature. Only authentic JPEG, PNG, WebP, or PDF documents are allowed."
            );
        }
        if (extensionMime != null && !extensionMime.equals(detectedMime)) {
            throw new BadRequestException("KYC file extension does not match its binary signature.");
        }

        return new ValidatedKycDocument(content, originalFilename, detectedMime);
    }

    static String detectSignatureMime(byte[] bytes) {
        if (bytes == null || bytes.length < 4) {
            return null;
        }
        // PDF header: %PDF-
        if (bytes.length >= 5
                && bytes[0] == 0x25
                && bytes[1] == 0x50
                && bytes[2] == 0x44
                && bytes[3] == 0x46
                && bytes[4] == 0x2D) {
            return "application/pdf";
        }
        return ImageFileValidator.detectSignatureMime(bytes);
    }

    private static String normalizeContentType(String contentType) {
        if (contentType == null) {
            return null;
        }
        String normalized = contentType.trim().toLowerCase(Locale.ROOT);
        int semicolon = normalized.indexOf(';');
        if (semicolon >= 0) {
            normalized = normalized.substring(0, semicolon).trim();
        }
        if ("image/jpg".equals(normalized) || "image/pjpeg".equals(normalized)) {
            return "image/jpeg";
        }
        return normalized;
    }

    private static String sanitizeFilename(String filename, String mimeType) {
        String fallbackExt = switch (mimeType) {
            case "application/pdf" -> "pdf";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> "jpg";
        };
        if (filename == null || filename.isBlank()) {
            return "kyc-document." + fallbackExt;
        }
        String normalized = filename.replace('\\', '/');
        int lastSlash = normalized.lastIndexOf('/');
        String baseName = lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
        baseName = baseName.replaceAll("[^A-Za-z0-9._-]", "_").trim();
        if (baseName.isEmpty() || baseName.startsWith(".")) {
            return "kyc-document." + fallbackExt;
        }
        return baseName.length() > 180 ? baseName.substring(baseName.length() - 180) : baseName;
    }

    private static String extractExtensionMime(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot <= 0 || dot == filename.length() - 1) {
            return null;
        }
        String ext = filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        String mapped = EXTENSION_TO_MIME.get(ext);
        if (mapped == null) {
            throw new BadRequestException(
                    "Unsupported KYC file extension '." + ext + "'. Only .jpg, .jpeg, .png, .webp, and .pdf files are allowed."
            );
        }
        return mapped;
    }

    private static String formatSizeLimit(long bytes) {
        if (bytes >= 1024L * 1024L && bytes % (1024L * 1024L) == 0) {
            return (bytes / (1024L * 1024L)) + " MB";
        }
        return Math.max(1L, bytes / 1024L) + " KB";
    }

    public record ValidatedKycDocument(byte[] content, String originalFilename, String contentType) {
    }
}
