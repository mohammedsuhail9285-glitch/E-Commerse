package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.config.CloudinaryProperties;
import com.ecommerce.dto.ProductImageResponse;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ImageStorageException;
import com.ecommerce.service.ImageStorageGateway.StoredImageResult;
import com.ecommerce.service.ProductImagePersistenceService.DeleteResult;
import com.ecommerce.service.ProductImagePersistenceService.ProductSnapshot;
import com.ecommerce.service.ProductImagePersistenceService.ReplaceResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class ProductImageServiceTest {

    private ProductImagePersistenceService persistenceService;
    private ImageStorageGateway storageGateway;
    private ProductImageService productImageService;

    private static final byte[] JPEG_BYTES = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};

    @BeforeEach
    void setUp() {
        persistenceService = mock(ProductImagePersistenceService.class);
        storageGateway = mock(ImageStorageGateway.class);
        CloudinaryProperties properties = new CloudinaryProperties(
                "demo", "key", "secret", "shopsphere/products", 5L * 1024L * 1024L, 10
        );
        productImageService = new ProductImageService(
                persistenceService,
                storageGateway,
                new ImageFileValidator(properties),
                properties
        );
    }

    @Test
    void uploadImagesStoresValidatedFilesAndCompensatesAlreadyUploadedAssetsOnFailure() {
        when(persistenceService.inspectForUpload(5L)).thenReturn(new ProductSnapshot(5L, "Headphones", 1));

        MockMultipartFile file1 = new MockMultipartFile("files", "front.jpg", "image/jpeg", JPEG_BYTES);
        MockMultipartFile file2 = new MockMultipartFile("files", "side.jpg", "image/jpeg", JPEG_BYTES);

        when(storageGateway.uploadProductImage(any(), eq("front.jpg"), eq("image/jpeg"), eq(5L)))
                .thenReturn(new StoredImageResult(
                        "https://res.cloudinary.com/demo/image/upload/front.jpg",
                        "shopsphere/products/product-5/front",
                        "jpg",
                        800,
                        600,
                        12000L
                ));
        when(storageGateway.uploadProductImage(any(), eq("side.jpg"), eq("image/jpeg"), eq(5L)))
                .thenThrow(new ImageStorageException("Upload failed"));

        assertThatThrownBy(() -> productImageService.uploadImages(5L, List.of(file1, file2), null))
                .isInstanceOf(ImageStorageException.class);

        verify(storageGateway).deleteImage("shopsphere/products/product-5/front");
        verify(persistenceService, never()).addUploadedImages(anyLong(), any(), any());
    }

    @Test
    void uploadImagesCompensatesCloudAssetsWhenDatabasePersistenceFails() {
        when(persistenceService.inspectForUpload(5L)).thenReturn(new ProductSnapshot(5L, "Headphones", 0));
        MockMultipartFile file1 = new MockMultipartFile("files", "front.jpg", "image/jpeg", JPEG_BYTES);

        when(storageGateway.uploadProductImage(any(), eq("front.jpg"), eq("image/jpeg"), eq(5L)))
                .thenReturn(new StoredImageResult(
                        "https://res.cloudinary.com/demo/image/upload/front.jpg",
                        "shopsphere/products/product-5/front",
                        "jpg",
                        800,
                        600,
                        12000L
                ));
        when(persistenceService.addUploadedImages(eq(5L), any(), any()))
                .thenThrow(new RuntimeException("DB write failure"));

        assertThatThrownBy(() -> productImageService.uploadImages(5L, List.of(file1), 0))
                .isInstanceOf(RuntimeException.class);

        verify(storageGateway).deleteImage("shopsphere/products/product-5/front");
    }

    @Test
    void uploadRejectsGalleryOverflowAndInvalidPrimaryIndexBeforeCallingCloud() {
        when(persistenceService.inspectForUpload(5L)).thenReturn(new ProductSnapshot(5L, "Headphones", 9));
        MockMultipartFile f1 = new MockMultipartFile("files", "a.jpg", "image/jpeg", JPEG_BYTES);
        MockMultipartFile f2 = new MockMultipartFile("files", "b.jpg", "image/jpeg", JPEG_BYTES);

        assertThatThrownBy(() -> productImageService.uploadImages(5L, List.of(f1, f2), null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("at most 10");

        assertThatThrownBy(() -> productImageService.uploadImages(5L, List.of(f1), 2))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("primary image index");

        verify(storageGateway, never()).uploadProductImage(any(), any(), any(), any());
    }

    @Test
    void replaceAndDeleteManageCloudCleanupWithoutTouchingLegacyExternalUrls() {
        MockMultipartFile replacement = new MockMultipartFile("file", "new.jpg", "image/jpeg", JPEG_BYTES);
        when(storageGateway.uploadProductImage(any(), eq("new.jpg"), eq("image/jpeg"), eq(5L)))
                .thenReturn(new StoredImageResult(
                        "https://res.cloudinary.com/demo/image/upload/new.jpg",
                        "shopsphere/products/product-5/new",
                        "jpg",
                        800,
                        600,
                        12000L
                ));
        ProductResponse updated = new ProductResponse(
                5L, "Headphones", "Desc", new BigDecimal("9999.00"),
                "Audio", "Sony", "AUD-05", "https://res.cloudinary.com/demo/image/upload/new.jpg",
                10, true, Instant.now(), Instant.now(),
                List.of(new ProductImageResponse(10L, "https://res.cloudinary.com/demo/image/upload/new.jpg", "Headphones", 0, true))
        );
        when(persistenceService.replaceImage(eq(5L), eq(10L), any()))
                .thenReturn(new ReplaceResult(updated, "shopsphere/products/product-5/old"));

        ProductResponse replaceResponse = productImageService.replaceImage(5L, 10L, replacement);
        assertThat(replaceResponse.imageUrl()).contains("new.jpg");
        verify(storageGateway).deleteImage("shopsphere/products/product-5/old");

        // Deleting a legacy external URL image (null storagePublicId) must NOT attempt cloud deletion
        when(persistenceService.deleteImage(5L, 11L)).thenReturn(new DeleteResult(updated, null));
        productImageService.deleteImage(5L, 11L);
        verify(storageGateway, never()).deleteImage(null);
    }
}
