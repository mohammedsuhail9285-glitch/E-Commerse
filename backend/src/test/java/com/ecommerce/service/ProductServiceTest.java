package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.ProductPermanentDeleteResponse;
import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductApprovalStatus;
import com.ecommerce.entity.ProductImage;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ResourceInUseException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.ProductReviewRepository;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.service.ImageStorageGateway.StoredImageResult;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

class ProductServiceTest {

    private ProductRepository productRepository;
    private OrderRepository orderRepository;
    private ImageStorageGateway imageStorageGateway;
    private ProductService productService;

    @BeforeEach
    void setUp() {
        productRepository = mock(ProductRepository.class);
        orderRepository = mock(OrderRepository.class);
        imageStorageGateway = mock(ImageStorageGateway.class);
        productService = new ProductService(productRepository, orderRepository, imageStorageGateway);
    }

    @Test
    void createProductNormalizesSkuAndSavesActiveProduct() {
        ProductRequest request = new ProductRequest(
                " Wireless Mouse ",
                "Ergonomic wireless mouse",
                new BigDecimal("1999.00"),
                " Electronics ",
                " Logitech ",
                " elc-log-01 ",
                "https://example.com/mouse.jpg",
                15,
                null
        );

        when(productRepository.existsBySkuIgnoreCase("ELC-LOG-01")).thenReturn(false);
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> {
            Product saved = invocation.getArgument(0);
            saved.setId(1L);
            saved.setCreatedAt(Instant.now());
            saved.setUpdatedAt(Instant.now());
            return saved;
        });

        ProductResponse response = productService.createProduct(request);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.name()).isEqualTo("Wireless Mouse");
        assertThat(response.sku()).isEqualTo("ELC-LOG-01");
        assertThat(response.active()).isTrue();
        assertThat(response.price()).isEqualByComparingTo("1999.00");
    }

    @Test
    void createProductStoresImportedCloudinaryUrlInsteadOfExternalUrl() {
        ExternalImageUrlImporter importer = mock(ExternalImageUrlImporter.class);
        ProductService importingService = new ProductService(
                productRepository,
                orderRepository,
                imageStorageGateway,
                null,
                null,
                importer
        );
        ProductRequest request = new ProductRequest(
                "Imported Mouse",
                "Mouse imported by server",
                new BigDecimal("1999.00"),
                "Electronics",
                "Logitech",
                "elc-import-01",
                "https://images.example.com/mouse.jpg",
                15,
                null
        );
        StoredImageResult imported = new StoredImageResult(
                "https://res.cloudinary.com/demo/image/upload/imported-mouse.jpg",
                "shopsphere/products/product-1/imported-mouse",
                "jpg",
                800,
                600,
                12000L
        );
        when(importer.importUrl("https://images.example.com/mouse.jpg", null))
                .thenReturn(imported);
        when(productRepository.existsBySkuIgnoreCase("ELC-IMPORT-01")).thenReturn(false);
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> {
            Product saved = invocation.getArgument(0);
            saved.setId(1L);
            saved.setCreatedAt(Instant.now());
            saved.setUpdatedAt(Instant.now());
            return saved;
        });

        ProductResponse response = importingService.createProduct(request);

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(captor.capture());
        assertThat(captor.getValue().getImageUrl()).isEqualTo(imported.url());
        assertThat(response.imageUrl()).isEqualTo(imported.url());
    }

    @Test
    void createProductRejectsImporterFailureWithoutSavingDatabase() {
        ExternalImageUrlImporter importer = mock(ExternalImageUrlImporter.class);
        ProductService importingService = new ProductService(
                productRepository,
                orderRepository,
                imageStorageGateway,
                null,
                null,
                importer
        );
        ProductRequest request = new ProductRequest(
                "Rejected Mouse",
                "Mouse with unsafe URL",
                new BigDecimal("1999.00"),
                "Electronics",
                "Logitech",
                "elc-rejected-01",
                "http://127.0.0.1/mouse.jpg",
                15,
                null
        );
        when(productRepository.existsBySkuIgnoreCase("ELC-REJECTED-01")).thenReturn(false);
        when(importer.importUrl("http://127.0.0.1/mouse.jpg", null))
                .thenThrow(new BadRequestException("Image URL must use HTTPS."));

        assertThatThrownBy(() -> importingService.createProduct(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("HTTPS");

        verify(productRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void productResponseIncludesApprovedReviewRatingAggregate() {
        Product product = new Product();
        product.setId(42L);
        product.setName("Rated Product");
        product.setPrice(new BigDecimal("10.00"));
        product.setCategory("Test");
        product.setBrand("Brand");
        product.setSku("RATE-42");
        product.setStockQuantity(3);
        product.setActive(true);
        when(productRepository.findById(42L)).thenReturn(Optional.of(product));

        ProductReviewRepository reviews = mock(ProductReviewRepository.class);
        ProductReviewRepository.RatingSummaryProjection summary =
                mock(ProductReviewRepository.RatingSummaryProjection.class);
        when(summary.getProductId()).thenReturn(42L);
        when(summary.getAverageRating()).thenReturn(4.3333);
        when(summary.getReviewCount()).thenReturn(3L);
        when(reviews.findRatingSummariesByProductIds(List.of(42L))).thenReturn(List.of(summary));

        ProductService ratedService = new ProductService(
                productRepository, orderRepository, imageStorageGateway, null, reviews);
        ProductResponse response = ratedService.getProductById(42L, true);

        assertThat(response.averageRating()).isEqualByComparingTo("4.33");
        assertThat(response.reviewCount()).isEqualTo(3);
    }

    @Test
    void createProductThrowsDuplicateExceptionWhenSkuAlreadyExists() {
        ProductRequest request = new ProductRequest(
                "Keyboard",
                "Mechanical keyboard",
                new BigDecimal("4999.00"),
                "Electronics",
                "Keychron",
                "elc-key-01",
                null,
                10,
                true
        );

        when(productRepository.existsBySkuIgnoreCase("ELC-KEY-01")).thenReturn(true);

        assertThatThrownBy(() -> productService.createProduct(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("ELC-KEY-01");
    }

    @Test
    void getProductByIdHidesInactiveProductWhenIncludeInactiveIsFalse() {
        Product inactive = buildSampleProduct(5L, "Old Speaker", "AUD-OLD-01", false);
        when(productRepository.findById(5L)).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> productService.getProductById(5L, false))
                .isInstanceOf(ResourceNotFoundException.class);

        ProductResponse adminView = productService.getProductById(5L, true);
        assertThat(adminView.active()).isFalse();
        assertThat(adminView.id()).isEqualTo(5L);
    }

    @Test
    void updateProductRejectsSkuOwnedByAnotherProduct() {
        Product existing = buildSampleProduct(10L, "Headphones", "AUD-01", true);
        when(productRepository.findById(10L)).thenReturn(Optional.of(existing));
        when(productRepository.existsBySkuIgnoreCaseAndIdNot("AUD-02", 10L)).thenReturn(true);

        ProductRequest updateRequest = new ProductRequest(
                "Headphones Updated",
                "Updated desc",
                new BigDecimal("5499.00"),
                "Audio",
                "Sony",
                "aud-02",
                null,
                8,
                true
        );

        assertThatThrownBy(() -> productService.updateProduct(10L, updateRequest))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("AUD-02");
    }

    @Test
    void deactivateProductSetsActiveToFalseWithoutDeleting() {
        Product existing = buildSampleProduct(7L, "Smartwatch", "WRB-07", true);
        when(productRepository.findById(7L)).thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductResponse response = productService.deactivateProduct(7L);

        assertThat(response.active()).isFalse();
        verify(productRepository).save(existing);
    }

    @Test
    @SuppressWarnings("unchecked")
    void getProductsReturnsPagedResultsAndValidatesSortField() {
        Product item = buildSampleProduct(1L, "Laptop Bag", "ACC-01", true);
        when(productRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(item)));

        PagedResponse<ProductResponse> result = productService.getProducts(
                "Bag",
                "Accessories",
                null,
                false,
                "price",
                "asc",
                0,
                12
        );

        assertThat(result.content()).hasSize(1);
        assertThat(result.totalElements()).isEqualTo(1L);

        assertThatThrownBy(() -> productService.getProducts(
                null, null, null, false, "invalidField", "asc", 0, 12
        )).isInstanceOf(BadRequestException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void getProductsSupportsFeaturedAndPriceSortingWithDeterministicIdTieBreaker() {
        Product item = buildSampleProduct(1L, "Laptop Bag", "ACC-01", true);
        when(productRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(item)));

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);

        productService.getProducts(null, null, null, null, null, false, "featured", "desc", 0, 12);
        verify(productRepository).findAll(any(Specification.class), pageableCaptor.capture());
        Pageable featuredPageable = pageableCaptor.getValue();
        assertThat(featuredPageable.getSort().getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(featuredPageable.getSort().getOrderFor("id").getDirection()).isEqualTo(Sort.Direction.ASC);

        productService.getProducts(null, null, new BigDecimal("500"), new BigDecimal("3000"), null, false, "price", "asc", 1, 6);
        verify(productRepository, org.mockito.Mockito.times(2)).findAll(any(Specification.class), pageableCaptor.capture());
        Pageable priceAscPageable = pageableCaptor.getValue();
        assertThat(priceAscPageable.getPageNumber()).isEqualTo(1);
        assertThat(priceAscPageable.getPageSize()).isEqualTo(6);
        assertThat(priceAscPageable.getSort().getOrderFor("price").getDirection()).isEqualTo(Sort.Direction.ASC);
        assertThat(priceAscPageable.getSort().getOrderFor("id").getDirection()).isEqualTo(Sort.Direction.ASC);

        productService.getProducts(null, null, null, null, null, false, "price", "desc", 0, 12);
        verify(productRepository, org.mockito.Mockito.times(3)).findAll(any(Specification.class), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("price").getDirection()).isEqualTo(Sort.Direction.DESC);

        productService.getProducts(null, null, null, null, null, false, "createdAt", "desc", 0, 12);
        verify(productRepository, org.mockito.Mockito.times(4)).findAll(any(Specification.class), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void getProductsRejectsInvalidPriceBoundsPaginationSortAndOverlongFilters() {
        assertThatThrownBy(() -> productService.getProducts(
                null, null, new BigDecimal("-1"), null, null, false, "createdAt", "desc", 0, 12
        )).isInstanceOf(BadRequestException.class).hasMessageContaining("Minimum price");

        assertThatThrownBy(() -> productService.getProducts(
                null, null, null, new BigDecimal("-0.01"), null, false, "createdAt", "desc", 0, 12
        )).isInstanceOf(BadRequestException.class).hasMessageContaining("Maximum price");

        assertThatThrownBy(() -> productService.getProducts(
                null, null, new BigDecimal("5000"), new BigDecimal("1000"), null, false, "createdAt", "desc", 0, 12
        )).isInstanceOf(BadRequestException.class).hasMessageContaining("cannot exceed maximum price");

        assertThatThrownBy(() -> productService.getProducts(
                null, null, null, null, null, false, "createdAt", "desc", -1, 12
        )).isInstanceOf(BadRequestException.class).hasMessageContaining("Page index");

        assertThatThrownBy(() -> productService.getProducts(
                null, null, null, null, null, false, "createdAt", "desc", 0, 0
        )).isInstanceOf(BadRequestException.class).hasMessageContaining("Page size");

        assertThatThrownBy(() -> productService.getProducts(
                null, null, null, null, null, false, "createdAt", "desc", 0, 51
        )).isInstanceOf(BadRequestException.class).hasMessageContaining("Page size");

        assertThatThrownBy(() -> productService.getProducts(
                null, null, null, null, null, false, "createdAt", "sideways", 0, 12
        )).isInstanceOf(BadRequestException.class).hasMessageContaining("sortDir");

        assertThatThrownBy(() -> productService.getProducts(
                "x".repeat(121), null, null, null, null, false, "createdAt", "desc", 0, 12
        )).isInstanceOf(BadRequestException.class).hasMessageContaining("Search query");

        assertThatThrownBy(() -> productService.getProducts(
                null, "c".repeat(81), null, null, null, false, "createdAt", "desc", 0, 12
        )).isInstanceOf(BadRequestException.class).hasMessageContaining("Category filter");
    }

    @Test
    @SuppressWarnings("unchecked")
    void getProductsHandlesEmptyResultsCleanly() {
        when(productRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(invocation -> Page.empty(invocation.getArgument(1)));

        PagedResponse<ProductResponse> result = productService.getProducts(
                "nonexistent-query",
                "Audio",
                new BigDecimal("100"),
                new BigDecimal("500"),
                null,
                false,
                "featured",
                "desc",
                0,
                12
        );

        assertThat(result.content()).isEmpty();
        assertThat(result.totalElements()).isZero();
        assertThat(result.totalPages()).isZero();
        assertThat(result.first()).isTrue();
        assertThat(result.last()).isTrue();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void buildFilterSpecificationSearchesDescriptionEscapesWildcardsAndCombinesFilters() {
        Root<Product> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);

        Path activePath = mock(Path.class);
        Path approvalStatusPath = mock(Path.class);
        Path sellerApprovalStatusPath = mock(Path.class);
        Path sellerActivePath = mock(Path.class);
        Path sellerUserIdPath = mock(Path.class);
        Path sellerUserActivePath = mock(Path.class);
        Path categoryPath = mock(Path.class);
        Path pricePath = mock(Path.class);
        Path namePath = mock(Path.class);
        Path descriptionPath = mock(Path.class);
        Path brandPath = mock(Path.class);
        Path skuPath = mock(Path.class);

        Join sellerJoin = mock(Join.class);
        Join sellerUserJoin = mock(Join.class);

        when(root.get("active")).thenReturn(activePath);
        when(root.get("approvalStatus")).thenReturn(approvalStatusPath);
        when(root.join("seller", JoinType.INNER)).thenReturn(sellerJoin);
        when(sellerJoin.get("approvalStatus")).thenReturn(sellerApprovalStatusPath);
        when(sellerJoin.get("active")).thenReturn(sellerActivePath);
        when(sellerJoin.join("user", JoinType.LEFT)).thenReturn(sellerUserJoin);
        when(sellerUserJoin.get("id")).thenReturn(sellerUserIdPath);
        when(sellerUserJoin.get("active")).thenReturn(sellerUserActivePath);
        when(root.get("category")).thenReturn(categoryPath);
        when(root.get("price")).thenReturn(pricePath);
        when(root.get("name")).thenReturn(namePath);
        when(root.get("description")).thenReturn(descriptionPath);
        when(root.get("brand")).thenReturn(brandPath);
        when(root.get("sku")).thenReturn(skuPath);

        Expression<String> lowerName = mock(Expression.class);
        Expression<String> lowerDesc = mock(Expression.class);
        Expression<String> lowerBrand = mock(Expression.class);
        Expression<String> lowerSku = mock(Expression.class);
        Expression<String> lowerCategory = mock(Expression.class);

        when(cb.lower(namePath)).thenReturn(lowerName);
        when(cb.lower(descriptionPath)).thenReturn(lowerDesc);
        when(cb.lower(brandPath)).thenReturn(lowerBrand);
        when(cb.lower(skuPath)).thenReturn(lowerSku);
        when(cb.lower(categoryPath)).thenReturn(lowerCategory);

        Predicate activePred = mock(Predicate.class);
        Predicate approvalPred = mock(Predicate.class);
        Predicate sellerApprovedPred = mock(Predicate.class);
        Predicate sellerActivePred = mock(Predicate.class);
        Predicate sellerUserNullPred = mock(Predicate.class);
        Predicate sellerUserActivePred = mock(Predicate.class);
        Predicate sellerUserOrPred = mock(Predicate.class);
        Predicate catPred = mock(Predicate.class);
        Predicate minPred = mock(Predicate.class);
        Predicate maxPred = mock(Predicate.class);
        Predicate searchOrPred = mock(Predicate.class);
        Predicate combinedPred = mock(Predicate.class);
        Predicate likePred = mock(Predicate.class);

        when(cb.isTrue(activePath)).thenReturn(activePred);
        when(cb.equal(approvalStatusPath, ProductApprovalStatus.APPROVED)).thenReturn(approvalPred);
        when(cb.equal(sellerApprovalStatusPath, SellerApprovalStatus.APPROVED)).thenReturn(sellerApprovedPred);
        when(cb.isTrue(sellerActivePath)).thenReturn(sellerActivePred);
        when(cb.isNull(sellerUserIdPath)).thenReturn(sellerUserNullPred);
        when(cb.isTrue(sellerUserActivePath)).thenReturn(sellerUserActivePred);
        when(cb.or(sellerUserNullPred, sellerUserActivePred)).thenReturn(sellerUserOrPred);
        when(cb.equal(lowerCategory, "audio")).thenReturn(catPred);
        when(cb.greaterThanOrEqualTo(pricePath, new BigDecimal("500.00"))).thenReturn(minPred);
        when(cb.lessThanOrEqualTo(pricePath, new BigDecimal("2500.00"))).thenReturn(maxPred);
        when(cb.like(any(Expression.class), any(String.class), eq('\\'))).thenReturn(likePred);
        when(cb.or(any(Predicate.class), any(Predicate.class), any(Predicate.class), any(Predicate.class), any(Predicate.class)))
                .thenReturn(searchOrPred);
        when(cb.and(any(Predicate[].class))).thenReturn(combinedPred);

        Specification<Product> spec = productService.buildFilterSpecification(
                "  100% _Wireless  ",
                " Audio ",
                new BigDecimal("500.00"),
                new BigDecimal("2500.00"),
                Boolean.FALSE,
                false
        );

        Predicate result = spec.toPredicate(root, query, cb);
        assertThat(result).isSameAs(combinedPred);

        verify(cb).isTrue(activePath);
        verify(cb).equal(approvalStatusPath, ProductApprovalStatus.APPROVED);
        verify(cb).equal(sellerApprovalStatusPath, SellerApprovalStatus.APPROVED);
        verify(cb).isTrue(sellerActivePath);
        verify(cb).equal(lowerCategory, "audio");
        verify(cb).greaterThanOrEqualTo(pricePath, new BigDecimal("500.00"));
        verify(cb).lessThanOrEqualTo(pricePath, new BigDecimal("2500.00"));

        String expectedPattern = "%100\\% \\_wireless%";
        verify(cb).like(lowerName, expectedPattern, '\\');
        verify(cb).like(lowerDesc, expectedPattern, '\\');
        verify(cb).like(lowerBrand, expectedPattern, '\\');
        verify(cb).like(lowerSku, expectedPattern, '\\');
        verify(cb).like(lowerCategory, expectedPattern, '\\');
    }

    @Test
    void permanentlyDeleteProductRemovesUnreferencedProductAndCleansUpCloudAssetsOnlyAfterDelete() {
        Product existing = buildSampleProduct(11L, "Desk Lamp", "HOM-11", false);
        ProductImage cloudImg = new ProductImage();
        cloudImg.setId(77L);
        cloudImg.setImageUrl("https://res.cloudinary.com/demo/lamp.jpg");
        cloudImg.setStoragePublicId("shopsphere/products/product-11/lamp");
        cloudImg.setDisplayOrder(0);
        cloudImg.setPrimaryImage(true);
        existing.replaceImages(List.of(cloudImg));

        when(productRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(existing));
        when(orderRepository.countOrderItemReferences(11L)).thenReturn(0L);

        ProductPermanentDeleteResponse result = productService.permanentlyDeleteProduct(11L);

        assertThat(result.deleted()).isTrue();
        assertThat(result.id()).isEqualTo(11L);
        assertThat(result.sku()).isEqualTo("HOM-11");
        verify(productRepository).delete(existing);
        verify(productRepository).flush();
        verify(imageStorageGateway).deleteImage("shopsphere/products/product-11/lamp");
    }

    @Test
    void legacyImageUrlIsPreservedInProductResponseGalleryWithoutCloudIds() {
        Product legacy = buildSampleProduct(21L, "Classic Bottle", "ACC-BOT-21", true);
        legacy.setImageUrl("https://example.com/legacy-bottle.jpg");
        when(productRepository.findById(21L)).thenReturn(Optional.of(legacy));

        ProductResponse response = productService.getProductById(21L, false);

        assertThat(response.imageUrl()).isEqualTo("https://example.com/legacy-bottle.jpg");
        assertThat(response.images()).hasSize(1);
        assertThat(response.images().get(0).imageUrl()).isEqualTo("https://example.com/legacy-bottle.jpg");
        assertThat(response.images().get(0).primary()).isTrue();
        assertThat(response.images().get(0).id()).isNull();
    }

    @Test
    void permanentlyDeleteProductRejectsInvalidIdMissingProductAndOrderReferences() {
        assertThatThrownBy(() -> productService.permanentlyDeleteProduct(0L))
                .isInstanceOf(BadRequestException.class);

        when(productRepository.findByIdForUpdate(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> productService.permanentlyDeleteProduct(404L))
                .isInstanceOf(ResourceNotFoundException.class);

        Product referenced = buildSampleProduct(12L, "Mechanical Keyboard", "ELC-12", true);
        when(productRepository.findByIdForUpdate(12L)).thenReturn(Optional.of(referenced));
        when(orderRepository.countOrderItemReferences(12L)).thenReturn(3L);

        assertThatThrownBy(() -> productService.permanentlyDeleteProduct(12L))
                .isInstanceOf(ResourceInUseException.class)
                .hasMessageContaining("referenced by existing customer orders")
                .hasMessageContaining("Deactivate");
        verify(productRepository, org.mockito.Mockito.never()).delete(any(Product.class));

        Product concurrentRace = buildSampleProduct(13L, "USB Hub", "ELC-13", true);
        when(productRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(concurrentRace));
        when(orderRepository.countOrderItemReferences(13L)).thenReturn(0L);
        org.mockito.Mockito.doThrow(new DataIntegrityViolationException("fk_order_item_product"))
                .when(productRepository).flush();

        assertThatThrownBy(() -> productService.permanentlyDeleteProduct(13L))
                .isInstanceOf(ResourceInUseException.class)
                .hasMessageContaining("Deactivate");
    }

    @Test
    void getProductsByIdsDeduplicatesPreservesRequestedOrderAndFiltersUnapprovedOrSuspended() {
        Product p1 = buildSampleProduct(10L, "Headphones", "AUD-10", true);
        Product p2 = buildSampleProduct(20L, "Keyboard", "ELC-20", true);
        Product pendingProduct = buildSampleProduct(30L, "Pending Item", "PEN-30", true);
        pendingProduct.setApprovalStatus(ProductApprovalStatus.PENDING_REVIEW);
        Product suspendedSellerProduct = buildSampleProduct(40L, "Suspended Shop Item", "SUS-40", true);
        suspendedSellerProduct.getSeller().setApprovalStatus(SellerApprovalStatus.SUSPENDED);

        when(productRepository.findStorefrontVisibleByIdIn(List.of(20L, 10L, 30L, 40L)))
                .thenReturn(List.of(p1, p2, pendingProduct, suspendedSellerProduct));

        List<ProductResponse> ordered = productService.getProductsByIds(List.of(20L, 10L, 30L, 40L, 20L, -1L));
        assertThat(ordered).extracting(ProductResponse::id).containsExactly(20L, 10L);

        assertThat(productService.getProductsByIds(List.of())).isEmpty();

        List<Long> oversized = java.util.stream.LongStream.rangeClosed(1, 51).boxed().toList();
        assertThatThrownBy(() -> productService.getProductsByIds(oversized))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("50");
    }

    @Test
    void getProductByIdHidesPendingRejectedOrSuspendedSellerProductsFromPublicStorefront() {
        Product pending = buildSampleProduct(51L, "Pending Coffee", "CF-51", true);
        pending.setApprovalStatus(ProductApprovalStatus.PENDING_REVIEW);
        when(productRepository.findById(51L)).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> productService.getProductById(51L, false))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(productService.getProductById(51L, true).id()).isEqualTo(51L);

        Product suspendedSellerItem = buildSampleProduct(52L, "Suspended Honey", "HN-52", true);
        suspendedSellerItem.getSeller().setApprovalStatus(SellerApprovalStatus.SUSPENDED);
        suspendedSellerItem.getSeller().setActive(false);
        when(productRepository.findById(52L)).thenReturn(Optional.of(suspendedSellerItem));

        assertThatThrownBy(() -> productService.getProductById(52L, false))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(productService.getProductById(52L, true).id()).isEqualTo(52L);
    }

    @Test
    void createProductAssociatesDefaultHouseSellerAndUpdatePreservesSeller() {
        SellerRepository sellerRepository = mock(SellerRepository.class, org.mockito.Mockito.CALLS_REAL_METHODS);
        ProductService sellerAwareService = new ProductService(
                productRepository,
                orderRepository,
                imageStorageGateway,
                sellerRepository
        );

        Seller houseSeller = new Seller();
        houseSeller.setId(1L);
        houseSeller.setShopName(Seller.HOUSE_SELLER_NAME);
        houseSeller.setSlug(Seller.HOUSE_SELLER_SLUG);
        houseSeller.setHouseSeller(true);
        houseSeller.setApprovalStatus(SellerApprovalStatus.APPROVED);
        houseSeller.setActive(true);

        ProductRequest createRequest = new ProductRequest(
                "Studio Monitor",
                "Reference studio monitor speaker",
                new BigDecimal("18500.00"),
                "Audio",
                "Yamaha",
                "aud-yam-hs5",
                "https://example.com/hs5.jpg",
                8,
                true
        );

        when(productRepository.existsBySkuIgnoreCase("AUD-YAM-HS5")).thenReturn(false);
        when(sellerRepository.findFirstByHouseSellerTrueOrderByIdAsc()).thenReturn(Optional.of(houseSeller));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> {
            Product saved = invocation.getArgument(0);
            saved.setId(99L);
            return saved;
        });

        ProductResponse created = sellerAwareService.createProduct(createRequest);
        assertThat(created.id()).isEqualTo(99L);

        ArgumentCaptor<Product> savedCaptor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getSeller()).isSameAs(houseSeller);

        Product existing = buildSampleProduct(99L, "Studio Monitor", "AUD-YAM-HS5", true);
        existing.setSeller(houseSeller);
        when(productRepository.findById(99L)).thenReturn(Optional.of(existing));
        when(productRepository.existsBySkuIgnoreCaseAndIdNot("AUD-YAM-HS5", 99L)).thenReturn(false);

        sellerAwareService.updateProduct(99L, createRequest);
        assertThat(existing.getSeller()).isSameAs(houseSeller);
    }

    private static Product buildSampleProduct(Long id, String name, String sku, boolean active) {
        Seller seller = new Seller();
        seller.setId(1L);
        seller.setShopName(Seller.HOUSE_SELLER_NAME);
        seller.setSlug(Seller.HOUSE_SELLER_SLUG);
        seller.setHouseSeller(true);
        seller.setApprovalStatus(SellerApprovalStatus.APPROVED);
        seller.setActive(true);

        Product p = new Product();
        p.setId(id);
        p.setSeller(seller);
        p.setName(name);
        p.setDescription("Sample description");
        p.setPrice(new BigDecimal("2999.00"));
        p.setCategory("Accessories");
        p.setBrand("BrandX");
        p.setSku(sku);
        p.setStockQuantity(10);
        p.setActive(active);
        p.setApprovalStatus(ProductApprovalStatus.APPROVED);
        p.setCreatedAt(Instant.now());
        p.setUpdatedAt(Instant.now());
        return p;
    }
}
