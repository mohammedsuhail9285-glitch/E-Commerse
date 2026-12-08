package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ecommerce.exception.BadRequestException;
import com.ecommerce.service.ImageFileValidator.ValidatedImage;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class ImageFileValidatorTest {

    private final ImageFileValidator validator = new ImageFileValidator(5L * 1024L * 1024L);

    @Test
    void acceptsValidJpegPngAndWebpImages() {
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        byte[] webpBytes = new byte[]{'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P'};

        ValidatedImage jpeg = validator.validate(
                new MockMultipartFile("files", "photo.jpg", "image/jpg", jpegBytes)
        );
        assertThat(jpeg.contentType()).isEqualTo("image/jpeg");
        assertThat(jpeg.originalFilename()).isEqualTo("photo.jpg");

        ValidatedImage png = validator.validate(
                new MockMultipartFile("files", "hero.png", "image/png", pngBytes)
        );
        assertThat(png.contentType()).isEqualTo("image/png");

        ValidatedImage webp = validator.validate(
                new MockMultipartFile("files", "shot.webp", "image/webp", webpBytes)
        );
        assertThat(webp.contentType()).isEqualTo("image/webp");
    }

    @Test
    void rejectsEmptyOversizedUnsupportedAndMismatchedFiles() {
        MockMultipartFile emptyFile = new MockMultipartFile("files", "empty.jpg", "image/jpeg", new byte[0]);
        assertThatThrownBy(() -> validator.validate(emptyFile))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("empty");

        byte[] oversized = new byte[5 * 1024 * 1024 + 1];
        oversized[0] = (byte) 0xFF;
        oversized[1] = (byte) 0xD8;
        oversized[2] = (byte) 0xFF;
        MockMultipartFile largeFile = new MockMultipartFile("files", "huge.jpg", "image/jpeg", oversized);
        assertThatThrownBy(() -> validator.validate(largeFile))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("5 MB");

        MockMultipartFile svgFile = new MockMultipartFile(
                "files",
                "vector.svg",
                "image/svg+xml",
                "<svg xmlns='http://www.w3.org/2000/svg'></svg>".getBytes(StandardCharsets.UTF_8)
        );
        assertThatThrownBy(() -> validator.validate(svgFile))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported image format");

        // Fake PNG magic bytes masquerading as .jpg / image/jpeg
        byte[] pngMagic = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        MockMultipartFile disguised = new MockMultipartFile("files", "trick.jpg", "image/jpeg", pngMagic);
        assertThatThrownBy(() -> validator.validate(disguised))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("signature");
    }
}
