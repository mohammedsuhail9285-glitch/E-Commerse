package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.dto.ProductResponse;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductImage;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.repository.ProductImageRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.service.ImageStorageGateway.StoredImageResult;
import com.ecommerce.service.ProductImagePersistenceService.DeleteResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProductImagePersistenceServiceTest {

    private ProductRepository productRepository;
    private ProductImageRepository productImageRepository;
    private ProductImagePersistenceService persistenceService;

    @BeforeEach
    void setUp() {
        productRepository = mock(ProductRepository.class);
        productImageRepository = mock(ProductImageRepository.class);
        persistenceService = new ProductImagePersistenceService(productRepository, productImageRepository);
    }

    @Test
    void addUploadedImagesMaterializesLegacyUrlAndSyncsPrimaryImage() {
        Product legacyProduct = productWithLegacyUrl(3L, "https://example.com/legacy.jpg");
        when(productRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(legacyProduct));
        when(productImageRepository.findByProductIdOrderByDisplayOrderAscIdAsc(3L)).thenReturn(List.of());
        when(productImageRepository.save(any(ProductImage.class))).thenAnswer(inv -> {
            ProductImage img = inv.getArgument(0);
            img.setId(100L);
            return img;
        });
        when(productImageRepository.saveAll(any())).thenAnswer(inv -> {
            List<ProductImage> list = inv.getArgument(0);
            long id = 101L;
            for (ProductImage img : list) {
                if (img.getId() == null) {
                    img.setId(id++);
                }
            }
            return list;
        });
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        StoredImageResult cloudUpload = new StoredImageResult(
                "https://res.cloudinary.com/demo/image/upload/v1/cloud.webp",
                "shopsphere/products/product-3/cloud",
                "webp",
                1000,
                800,
                32000L
        );

        ProductResponse response = persistenceService.addUploadedImages(3L, List.of(cloudUpload), 0);

        assertThat(response.images()).hasSize(2);
        assertThat(response.images().get(0).imageUrl()).isEqualTo("https://example.com/legacy.jpg");
        assertThat(response.images().get(0).primary()).isFalse();
        assertThat(response.images().get(1).imageUrl()).isEqualTo("https://res.cloudinary.com/demo/image/upload/v1/cloud.webp");
        assertThat(response.images().get(1).primary()).isTrue();
        assertThat(response.imageUrl()).isEqualTo("https://res.cloudinary.com/demo/image/upload/v1/cloud.webp");
    }

    @Test
    void deleteImagePromotesRemainingPrimaryAndPreservesProductWhenEmpty() {
        Product product = productWithLegacyUrl(4L, "https://res.cloudinary.com/demo/img1.jpg");
        ProductImage img1 = galleryEntity(21L, product, "https://res.cloudinary.com/demo/img1.jpg", "pub-1", 0, true);
        ProductImage img2 = galleryEntity(22L, product, "https://res.cloudinary.com/demo/img2.jpg", "pub-2", 1, false);
        product.replaceImages(List.of(img1, img2));

        when(productRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(product));
        when(productImageRepository.findByProductIdOrderByDisplayOrderAscIdAsc(4L))
                .thenReturn(List.of(img1, img2));
        when(productImageRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        DeleteResult afterFirstDelete = persistenceService.deleteImage(4L, 21L);
        assertThat(afterFirstDelete.deletedPublicId()).isEqualTo("pub-1");
        assertThat(afterFirstDelete.product().imageUrl()).isEqualTo("https://res.cloudinary.com/demo/img2.jpg");
        assertThat(afterFirstDelete.product().images()).hasSize(1);
        assertThat(afterFirstDelete.product().images().get(0).primary()).isTrue();

        // Removing final remaining image clears imageUrl safely without deleting the product
        when(productImageRepository.findByProductIdOrderByDisplayOrderAscIdAsc(4L))
                .thenReturn(List.of(img2));
        DeleteResult afterSecondDelete = persistenceService.deleteImage(4L, 22L);
        assertThat(afterSecondDelete.deletedPublicId()).isEqualTo("pub-2");
        assertThat(afterSecondDelete.product().imageUrl()).isNull();
        assertThat(afterSecondDelete.product().images()).isEmpty();
        verify(productRepository, org.mockito.Mockito.times(2)).save(product);
    }

    @Test
    void reorderImagesRejectsMissingDuplicateOrForeignImageIds() {
        Product product = productWithLegacyUrl(7L, "https://res.cloudinary.com/demo/img1.jpg");
        ProductImage img1 = galleryEntity(31L, product, "https://res.cloudinary.com/demo/img1.jpg", "pub-1", 0, true);
        ProductImage img2 = galleryEntity(32L, product, "https://res.cloudinary.com/demo/img2.jpg", "pub-2", 1, false);
        product.replaceImages(List.of(img1, img2));

        when(productRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(product));
        when(productImageRepository.findByProductIdOrderByDisplayOrderAscIdAsc(7L))
                .thenReturn(List.of(img1, img2));

        assertThatThrownBy(() -> persistenceService.reorderImages(7L, List.of(31L, 31L)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("duplicate");

        assertThatThrownBy(() -> persistenceService.reorderImages(7L, List.of(31L)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("every image");

        assertThatThrownBy(() -> persistenceService.reorderImages(7L, List.of(31L, 999L)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("does not belong");
    }

    private static Product productWithLegacyUrl(Long id, String url) {
        Product p = new Product();
        p.setId(id);
        p.setName("Camera");
        p.setDescription("Mirrorless camera");
        p.setPrice(new BigDecimal("49999.00"));
        p.setCategory("Electronics");
        p.setBrand("Sony");
        p.setSku("ELC-CAM-" + id);
        p.setImageUrl(url);
        p.setStockQuantity(5);
        p.setActive(true);
        p.setCreatedAt(Instant.now());
        p.setUpdatedAt(Instant.now());
        return p;
    }

    private static ProductImage galleryEntity(
            Long id, Product product, String url, String publicId, int order, boolean primary
    ) {
        ProductImage img = new ProductImage();
        img.setId(id);
        img.setProduct(product);
        img.setImageUrl(url);
        img.setStoragePublicId(publicId);
        img.setAltText(product.getName());
        img.setDisplayOrder(order);
        img.setPrimaryImage(primary);
        return img;
    }
}
