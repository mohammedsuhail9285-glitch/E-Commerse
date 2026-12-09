package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ecommerce.exception.BadRequestException;
import com.ecommerce.service.KycDocumentValidator.ValidatedKycDocument;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class KycDocumentValidatorTest {

    private final KycDocumentValidator validator = new KycDocumentValidator(5L * 1024L * 1024L);

    @Test
    void acceptsValidJpegPngWebpAndPdfDocumentsAndSanitizesFilename() {
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        byte[] webpBytes = new byte[]{'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P'};
        byte[] pdfBytes = "%PDF-1.7\n1 0 obj\n".getBytes(StandardCharsets.US_ASCII);

        ValidatedKycDocument jpeg = validator.validate(
                new MockMultipartFile("file", "pan.jpg", "image/jpg; charset=utf-8", jpegBytes)
        );
        assertThat(jpeg.contentType()).isEqualTo("image/jpeg");
        assertThat(jpeg.originalFilename()).isEqualTo("pan.jpg");

        ValidatedKycDocument png = validator.validate(
                new MockMultipartFile("file", "cheque.png", "image/png", pngBytes)
        );
        assertThat(png.contentType()).isEqualTo("image/png");

        ValidatedKycDocument webp = validator.validate(
                new MockMultipartFile("file", "license.webp", "image/webp", webpBytes)
        );
        assertThat(webp.contentType()).isEqualTo("image/webp");

        ValidatedKycDocument pdf = validator.validate(
                new MockMultipartFile("file", "../../secret/gst cert 2026.pdf", "application/pdf", pdfBytes)
        );
        assertThat(pdf.contentType()).isEqualTo("application/pdf");
        assertThat(pdf.originalFilename()).isEqualTo("gst_cert_2026.pdf");
    }

    @Test
    void rejectsEmptyOversizedUnsupportedExtensionMismatchAndForgedSignatures() {
        MockMultipartFile empty = new MockMultipartFile("file", "empty.pdf", "application/pdf", new byte[0]);
        assertThatThrownBy(() -> validator.validate(empty))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("empty");

        byte[] oversizedPdf = new byte[5 * 1024 * 1024 + 1];
        oversizedPdf[0] = '%';
        oversizedPdf[1] = 'P';
        oversizedPdf[2] = 'D';
        oversizedPdf[3] = 'F';
        oversizedPdf[4] = '-';
        MockMultipartFile largeFile = new MockMultipartFile("file", "huge.pdf", "application/pdf", oversizedPdf);
        assertThatThrownBy(() -> validator.validate(largeFile))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("5 MB");

        MockMultipartFile htmlFile = new MockMultipartFile(
                "file",
                "payload.html",
                "text/html",
                "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8)
        );
        assertThatThrownBy(() -> validator.validate(htmlFile))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported KYC document format");

        byte[] pdfBytes = "%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII);
        MockMultipartFile extMismatch = new MockMultipartFile("file", "fake.jpg", "application/pdf", pdfBytes);
        assertThatThrownBy(() -> validator.validate(extMismatch))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("extension");

        byte[] pngMagic = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        MockMultipartFile disguisedPdf = new MockMultipartFile("file", "fake.pdf", "application/pdf", pngMagic);
        assertThatThrownBy(() -> validator.validate(disguisedPdf))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("signature");

        MockMultipartFile unsupportedExtension = new MockMultipartFile("file", "script.exe", "application/pdf", pdfBytes);
        assertThatThrownBy(() -> validator.validate(unsupportedExtension))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported KYC file extension");
    }
}
