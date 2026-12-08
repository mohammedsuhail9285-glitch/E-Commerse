package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import com.ecommerce.config.CloudinaryProperties;
import com.ecommerce.exception.ImageStorageException;
import com.ecommerce.service.ImageStorageGateway.StoredImageResult;
import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CloudinaryImageStorageGatewayTest {

    @Test
    void uploadRejectsCleanlyWith503WhenCredentialsAreNotConfigured() {
        CloudinaryProperties unconfigured = new CloudinaryProperties("", "", "", "shopsphere/products");
        CloudinaryImageStorageGateway gateway = new CloudinaryImageStorageGateway(unconfigured);

        assertThat(gateway.isConfigured()).isFalse();
        assertThatThrownBy(() -> gateway.uploadProductImage(new byte[]{1, 2, 3}, "a.jpg", "image/jpeg", 7L))
                .isInstanceOf(ImageStorageException.class)
                .satisfies(ex -> assertThat(((ImageStorageException) ex).getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));

        // Deletion is safely a no-op when unconfigured or missing publicId
        gateway.deleteImage(null);
        gateway.deleteImage("");
        gateway.deleteImage("shopsphere/products/sample");
    }

    @Test
    @SuppressWarnings("unchecked")
    void uploadAndDeleteInvokeCloudinarySdkAndHandleFailures() throws Exception {
        CloudinaryProperties configured = new CloudinaryProperties(
                "demo-cloud", "demo-key", "demo-secret", "shopsphere/products"
        );
        Cloudinary cloudinary = mock(Cloudinary.class);
        Uploader uploader = mock(Uploader.class);
        when(cloudinary.uploader()).thenReturn(uploader);

        when(uploader.upload(any(byte[].class), any(Map.class))).thenReturn(Map.of(
                "secure_url", "https://res.cloudinary.com/demo-cloud/image/upload/v1/shopsphere/products/product-4/hero.webp",
                "public_id", "shopsphere/products/product-4/hero",
                "format", "webp",
                "width", 1200,
                "height", 900,
                "bytes", 45678L
        ));

        CloudinaryImageStorageGateway gateway = new CloudinaryImageStorageGateway(configured, cloudinary);
        assertThat(gateway.isConfigured()).isTrue();

        StoredImageResult uploaded = gateway.uploadProductImage(
                new byte[]{1, 2, 3}, "hero.webp", "image/webp", 4L
        );
        assertThat(uploaded.url()).startsWith("https://res.cloudinary.com/");
        assertThat(uploaded.storagePublicId()).isEqualTo("shopsphere/products/product-4/hero");
        assertThat(uploaded.format()).isEqualTo("webp");

        when(uploader.destroy(eq("shopsphere/products/product-4/hero"), any(Map.class)))
                .thenReturn(Map.of("result", "ok"));
        gateway.deleteImage("shopsphere/products/product-4/hero");
        verify(uploader).destroy(eq("shopsphere/products/product-4/hero"), any(Map.class));

        when(uploader.destroy(eq("shopsphere/products/product-4/missing"), any(Map.class)))
                .thenReturn(Map.of("result", "not found"));
        gateway.deleteImage("shopsphere/products/product-4/missing");

        when(uploader.upload(any(byte[].class), any(Map.class))).thenThrow(new IOException("Cloudinary timeout"));
        assertThatThrownBy(() -> gateway.uploadProductImage(new byte[]{1, 2, 3}, "a.jpg", "image/jpeg", 4L))
                .isInstanceOf(ImageStorageException.class)
                .satisfies(ex -> assertThat(((ImageStorageException) ex).getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }
}
