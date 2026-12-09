package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import com.ecommerce.config.CloudinaryProperties;
import com.ecommerce.exception.ImageStorageException;
import com.ecommerce.service.KycDocumentStorageGateway.StoredPrivateDocument;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CloudinaryKycDocumentStorageGatewayTest {

    @Test
    void unconfiguredGatewayFailsClosedOnUploadAndDownloadAndNoOpsDelete() {
        CloudinaryProperties unconfigured = new CloudinaryProperties("", "", "", "shopsphere/products");
        CloudinaryKycDocumentStorageGateway gateway = new CloudinaryKycDocumentStorageGateway(unconfigured);

        assertThat(gateway.isConfigured()).isFalse();
        assertThatThrownBy(() -> gateway.uploadPrivateDocument(new byte[]{1, 2, 3}, "pan.pdf", "application/pdf", 7L))
                .isInstanceOf(ImageStorageException.class)
                .satisfies(ex -> assertThat(((ImageStorageException) ex).getStatus())
                        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> gateway.downloadPrivateDocument("shopsphere/seller-kyc/seller-7/abc", "raw", "application/pdf"))
                .isInstanceOf(ImageStorageException.class)
                .satisfies(ex -> assertThat(((ImageStorageException) ex).getStatus())
                        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));

        gateway.deletePrivateDocument("shopsphere/seller-kyc/seller-7/abc", "raw");
    }

    @Test
    @SuppressWarnings("unchecked")
    void uploadDownloadAndDeleteUsePrivateAssetOptionsAndValidateCloudResponses() throws Exception {
        CloudinaryProperties configured = new CloudinaryProperties(
                "demo-cloud",
                "demo-key",
                "demo-secret",
                "shopsphere/products",
                "shopsphere/seller-kyc",
                5_242_880L,
                10,
                5_242_880L
        );
        Cloudinary cloudinary = mock(Cloudinary.class);
        Uploader uploader = mock(Uploader.class);
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<byte[]> httpResponse = mock(HttpResponse.class);

        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.upload(any(byte[].class), any(Map.class))).thenReturn(Map.of(
                "public_id", "shopsphere/seller-kyc/seller-12/kyc-uuid.pdf",
                "bytes", 2048L
        ));

        CloudinaryKycDocumentStorageGateway gateway =
                new CloudinaryKycDocumentStorageGateway(configured, cloudinary, httpClient);

        assertThat(gateway.isConfigured()).isTrue();
        byte[] samplePdf = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);
        StoredPrivateDocument stored = gateway.uploadPrivateDocument(
                samplePdf, "gst.pdf", "application/pdf", 12L
        );
        assertThat(stored.storagePublicId()).isEqualTo("shopsphere/seller-kyc/seller-12/kyc-uuid.pdf");
        assertThat(stored.storageResourceType()).isEqualTo("raw");
        assertThat(stored.byteSize()).isEqualTo(2048L);

        verify(uploader).upload(any(byte[].class), argThat(options -> {
            Object publicIdOption = options.get("public_id");
            return "private".equals(options.get("type"))
                    && "raw".equals(options.get("resource_type"))
                    && "shopsphere/seller-kyc/seller-12".equals(options.get("folder"))
                    && Boolean.FALSE.equals(options.get("use_filename"))
                    && Boolean.FALSE.equals(options.get("unique_filename"))
                    && publicIdOption instanceof String idStr
                    && idStr.startsWith("kyc-")
                    && idStr.endsWith(".pdf");
        }));

        // Raw PDF privateDownload passes empty string "" for format (extension lives in public_id)
        when(cloudinary.privateDownload(
                eq("shopsphere/seller-kyc/seller-12/kyc-uuid.pdf"),
                eq(""),
                any(Map.class)
        )).thenReturn("https://api.cloudinary.com/v1_1/demo-cloud/raw/download?signature=abc");
        when(httpResponse.statusCode()).thenReturn(200);
        when(httpResponse.body()).thenReturn(samplePdf);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(httpResponse);

        byte[] downloaded = gateway.downloadPrivateDocument(
                "shopsphere/seller-kyc/seller-12/kyc-uuid.pdf",
                "raw",
                "application/pdf"
        );
        assertThat(downloaded).isEqualTo(samplePdf);
        verify(cloudinary).privateDownload(
                eq("shopsphere/seller-kyc/seller-12/kyc-uuid.pdf"),
                eq(""),
                argThat(options -> "private".equals(options.get("type"))
                        && "raw".equals(options.get("resource_type"))
                        && Boolean.FALSE.equals(options.get("attachment")))
        );

        // Private PNG image still passes explicit image format "png"
        byte[] samplePng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47};
        when(cloudinary.privateDownload(
                eq("shopsphere/seller-kyc/seller-12/pan_img"),
                eq("png"),
                any(Map.class)
        )).thenReturn("https://api.cloudinary.com/v1_1/demo-cloud/image/download?signature=img");
        when(httpResponse.body()).thenReturn(samplePng);
        assertThat(gateway.downloadPrivateDocument("shopsphere/seller-kyc/seller-12/pan_img", "image", "image/png"))
                .isEqualTo(samplePng);
        verify(cloudinary).privateDownload(
                eq("shopsphere/seller-kyc/seller-12/pan_img"),
                eq("png"),
                argThat(options -> "private".equals(options.get("type")) && "image".equals(options.get("resource_type")))
        );

        when(httpResponse.statusCode()).thenReturn(404);
        assertThatThrownBy(() -> gateway.downloadPrivateDocument(
                "shopsphere/seller-kyc/seller-12/kyc-uuid.pdf",
                "raw",
                "application/pdf"
        ))
                .isInstanceOf(ImageStorageException.class)
                .satisfies(ex -> assertThat(((ImageStorageException) ex).getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));

        when(uploader.destroy(eq("shopsphere/seller-kyc/seller-12/kyc-uuid.pdf"), any(Map.class)))
                .thenReturn(Map.of("result", "ok"));
        gateway.deletePrivateDocument("shopsphere/seller-kyc/seller-12/kyc-uuid.pdf", "raw");
        verify(uploader).destroy(
                eq("shopsphere/seller-kyc/seller-12/kyc-uuid.pdf"),
                argThat(options -> "private".equals(options.get("type")) && "raw".equals(options.get("resource_type")))
        );

        when(uploader.upload(any(byte[].class), any(Map.class))).thenThrow(new IOException("Cloudinary network failure"));
        assertThatThrownBy(() -> gateway.uploadPrivateDocument(samplePdf, "gst.pdf", "application/pdf", 12L))
                .isInstanceOf(ImageStorageException.class)
                .satisfies(ex -> assertThat(((ImageStorageException) ex).getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }
}
