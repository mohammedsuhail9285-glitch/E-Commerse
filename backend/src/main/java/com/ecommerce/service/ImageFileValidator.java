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
 * Validates product image uploads by checking non-emptiness, file size bounds,
 * filename extension, declared MIME type, and actual binary file signatures.
 */
@Component
public class ImageFileValidator {

    private static final Set<String> SUPPORTED_MIME_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp"
    );

    private static final Map<String, String> EXTENSION_TO_MIME = Map.of(
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "webp", "image/webp"
    );

    private final long maxFileSizeBytes;

    @Autowired
    public ImageFileValidator(CloudinaryProperties properties) {
        this(properties.getMaxFileSizeBytes());
    }

    public ImageFileValidator(long maxFileSizeBytes) {
        this.maxFileSizeBytes = maxFileSizeBytes;
    }

    public ValidatedImage validate(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new BadRequestException("Image file must not be empty.");
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new BadRequestException(
                    "Image file exceeds the maximum allowed size of " + formatSizeLimit(maxFileSizeBytes) + "."
            );
        }

        String declaredMime = normalizeContentType(file.getContentType());
        if (declaredMime == null || !SUPPORTED_MIME_TYPES.contains(declaredMime)) {
            throw new BadRequestException(
                    "Unsupported image format. Only JPEG, PNG, and WebP images are allowed."
            );
        }

        String originalFilename = sanitizeFilename(file.getOriginalFilename());
        String extensionMime = extractExtensionMime(originalFilename);
        if (extensionMime != null && !extensionMime.equals(declaredMime)) {
            throw new BadRequestException(
                    "Image file extension does not match its content type."
            );
        }

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException("Unable to read uploaded image file.");
        }

        if (content.length == 0) {
            throw new BadRequestException("Image file must not be empty.");
        }
        if (content.length > maxFileSizeBytes) {
            throw new BadRequestException(
                    "Image file exceeds the maximum allowed size of " + formatSizeLimit(maxFileSizeBytes) + "."
            );
        }

        String detectedMime = detectSignatureMime(content);
        if (detectedMime == null || !detectedMime.equals(declaredMime)) {
            throw new BadRequestException(
                    "Invalid or corrupted image file signature. Only authentic JPEG, PNG, and WebP images are allowed."
            );
        }
        if (extensionMime != null && !extensionMime.equals(detectedMime)) {
            throw new BadRequestException(
                    "Image file extension does not match its binary image signature."
            );
        }

        return new ValidatedImage(content, originalFilename, detectedMime);
    }

    static String detectSignatureMime(byte[] bytes) {
        if (bytes == null || bytes.length < 3) {
            return null;
        }
        // JPEG SOI marker: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        // PNG 8-byte header: 89 50 4E 47 0D 0A 1A 0A
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A) {
            return "image/png";
        }
        // WebP header: RIFF....WEBP
        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    private static String normalizeContentType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return null;
        }
        String base = contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        if ("image/jpg".equals(base)) {
            return "image/jpeg";
        }
        return base;
    }

    private static String extractExtensionMime(String filename) {
        if (filename == null) {
            return null;
        }
        int dotIdx = filename.lastIndexOf('.');
        if (dotIdx < 0 || dotIdx == filename.length() - 1) {
            return null;
        }
        String ext = filename.substring(dotIdx + 1).toLowerCase(Locale.ROOT);
        String mapped = EXTENSION_TO_MIME.get(ext);
        if (mapped == null) {
            throw new BadRequestException(
                    "Unsupported image file extension '." + ext + "'. Only .jpg, .jpeg, .png, and .webp are allowed."
            );
        }
        return mapped;
    }

    private static String sanitizeFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "product-image";
        }
        String clean = filename.replace('\\', '/');
        int slashIdx = clean.lastIndexOf('/');
        String basename = slashIdx >= 0 ? clean.substring(slashIdx + 1) : clean;
        return basename.isBlank() ? "product-image" : basename.trim();
    }

    private static String formatSizeLimit(long maxBytes) {
        if (maxBytes % (1024L * 1024L) == 0) {
            return (maxBytes / (1024L * 1024L)) + " MB";
        }
        return maxBytes + " bytes";
    }

    public record ValidatedImage(byte[] content, String originalFilename, String contentType) {
    }
}
