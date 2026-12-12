package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.dto.ProductModerationPayloads.SellerInventoryUpdateRequest;
import com.ecommerce.dto.ProductPermanentDeleteResponse;
import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.SellerProductDashboardStatsResponse;
import com.ecommerce.dto.SellerProductResponse;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductApprovalStatus;
import com.ecommerce.entity.ProductImage;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.entity.User;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.exception.ResourceInUseException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.ProductImageRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.ProductRepository.SellerProductStatsProjection;
import com.ecommerce.service.ImageStorageGateway.StoredImageResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SellerProductServiceTest {

    private ProductRepository productRepository;
    private ProductImageRepository productImageRepository;
    private OrderRepository orderRepository;
    private SellerAccountService sellerAccountService;
    private ImageStorageGateway imageStorageGateway;
    private SellerProductService sellerProductService;
    private ProductImagePersistenceService imagePersistenceService;

    @BeforeEach
    void setUp() {
        productRepository = mock(ProductRepository.class);
        productImageRepository = mock(ProductImageRepository.class);
        orderRepository = mock(OrderRepository.class);
        sellerAccountService = mock(SellerAccountService.class);
        imageStorageGateway = mock(ImageStorageGateway.class);

        sellerProductService = new SellerProductService(
                productRepository,
                orderRepository,
                sellerAccountService,
                imageStorageGateway
        );
        imagePersistenceService = new ProductImagePersistenceService(
                productRepository,
                productImageRepository
        );
    }

    @Test
    void createSellerProductBindsAuthenticatedSellerAndStartsInPendingReview() {
        Seller operational = seller(10L, 100L, SellerApprovalStatus.APPROVED, true);
        when(sellerAccountService.requireOperationalSeller(100L)).thenReturn(operational);
        when(productRepository.existsBySkuIgnoreCase("POL-OIL-01")).thenReturn(false);
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(inv -> {
            Product saved = inv.getArgument(0);
            saved.setId(55L);
            saved.setCreatedAt(Instant.now());
            saved.setUpdatedAt(Instant.now());
            return saved;
        });

        SellerProductResponse created = sellerProductService.createSellerProduct(100L, request(
                "Pollachi Cold Pressed Coconut Oil",
                "Pure wood-pressed coconut oil from Pollachi.",
                new BigDecimal("499.00"),
                "Grocery",
                "Kovai Naturals",
                "pol-oil-01",
                "https://res.cloudinary.com/demo/image/upload/v1/oil.jpg",
                25,
                true
        ));

        assertThat(created.id()).isEqualTo(55L);
        assertThat(created.sellerId()).isEqualTo(10L);
        assertThat(created.sellerName()).isEqualTo("Shop 10");
        assertThat(created.approvalStatus()).isEqualTo(ProductApprovalStatus.PENDING_REVIEW);
        assertThat(created.active()).isTrue();
    }

    @Test
    void createSellerProductStoresImportedCloudinaryUrlInsteadOfExternalUrl() {
        ExternalImageUrlImporter importer = mock(ExternalImageUrlImporter.class);
        SellerProductService importingService = new SellerProductService(
                productRepository,
                orderRepository,
                sellerAccountService,
                imageStorageGateway,
                importer
        );
        Seller operational = seller(10L, 100L, SellerApprovalStatus.APPROVED, true);
        when(sellerAccountService.requireOperationalSeller(100L)).thenReturn(operational);
        when(productRepository.existsBySkuIgnoreCase("POL-IMPORT-01")).thenReturn(false);
        when(importer.importUrl("https://images.example.com/imported.jpg", null))
                .thenReturn(new StoredImageResult(
                        "https://res.cloudinary.com/demo/image/upload/imported.jpg",
                        "shopsphere/products/imported",
                        "jpg",
                        800,
                        600,
                        12000L
                ));
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(invocation -> {
            Product saved = invocation.getArgument(0);
            saved.setId(56L);
            saved.setCreatedAt(Instant.now());
            saved.setUpdatedAt(Instant.now());
            return saved;
        });

        SellerProductResponse created = importingService.createSellerProduct(100L, request(
                "Imported Oil",
                "Imported from a public HTTPS image",
                new BigDecimal("499.00"),
                "Grocery",
                "Kovai",
                "pol-import-01",
                "https://images.example.com/imported.jpg",
                25,
                true
        ));

        assertThat(created.imageUrl()).isEqualTo(
                "https://res.cloudinary.com/demo/image/upload/imported.jpg"
        );
    }

    @Test
    void duplicateSkuReturnsConflictWithoutLeakingOwningSellerInformation() {
        Seller operational = seller(10L, 100L, SellerApprovalStatus.APPROVED, true);
        when(sellerAccountService.requireOperationalSeller(100L)).thenReturn(operational);
        when(productRepository.existsBySkuIgnoreCase("TAKEN-SKU")).thenReturn(true);

        assertThatThrownBy(() -> sellerProductService.createSellerProduct(100L, request(
                "Honey Jar",
                "Wildflower honey",
                new BigDecimal("350.00"),
                "Grocery",
                "Secret Competitor",
                "taken-sku",
                null,
                10,
                true
        )))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("TAKEN-SKU")
                .hasMessageNotContaining("Secret")
                .hasMessageNotContaining("Shop ");
    }

    @Test
    void priceStockAndActiveUpdatesPreserveApprovedStatusWhileContentOrImageEditsRequireReModeration() {
        Seller operational = seller(10L, 100L, SellerApprovalStatus.APPROVED, true);
        Product approved = product(70L, operational, ProductApprovalStatus.APPROVED, true);
        User admin = new User();
        admin.setId(1L);
        approved.setModeratedByAdmin(admin);
        approved.setModeratedAt(Instant.now().minusSeconds(3600));

        when(sellerAccountService.requireOperationalSeller(100L)).thenReturn(operational);
        when(productRepository.findByIdAndSellerId(70L, 10L)).thenReturn(Optional.of(approved));
        when(productRepository.existsBySkuIgnoreCaseAndIdNot("SKU-70", 70L)).thenReturn(false);
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        // 1. Price/stock/active update on PUT preserves APPROVED
        SellerProductResponse afterPriceUpdate = sellerProductService.updateSellerProduct(100L, 70L, request(
                approved.getName(),
                approved.getDescription(),
                new BigDecimal("849.00"),
                approved.getCategory(),
                approved.getBrand(),
                approved.getSku(),
                approved.getImageUrl(),
                42,
                false
        ));
        assertThat(afterPriceUpdate.approvalStatus()).isEqualTo(ProductApprovalStatus.APPROVED);
        assertThat(afterPriceUpdate.price()).isEqualByComparingTo("849.00");
        assertThat(afterPriceUpdate.stockQuantity()).isEqualTo(42);
        assertThat(afterPriceUpdate.active()).isFalse();

        // 2. Quick inventory & status endpoints preserve APPROVED
        SellerProductResponse afterQuickInv = sellerProductService.updateSellerProductInventory(
                100L, 70L, new SellerInventoryUpdateRequest(new BigDecimal("799.00"), 30)
        );
        assertThat(afterQuickInv.approvalStatus()).isEqualTo(ProductApprovalStatus.APPROVED);

        SellerProductResponse afterReactivate = sellerProductService.updateSellerProductStatus(100L, 70L, true);
        assertThat(afterReactivate.approvalStatus()).isEqualTo(ProductApprovalStatus.APPROVED);
        assertThat(afterReactivate.active()).isTrue();

        // 3. Name or description change triggers PENDING_REVIEW and clears prior moderation fields
        SellerProductResponse afterNameEdit = sellerProductService.updateSellerProduct(100L, 70L, request(
                "Renamed Honey Jar",
                approved.getDescription(),
                new BigDecimal("799.00"),
                approved.getCategory(),
                approved.getBrand(),
                approved.getSku(),
                approved.getImageUrl(),
                30,
                true
        ));
        assertThat(afterNameEdit.approvalStatus()).isEqualTo(ProductApprovalStatus.PENDING_REVIEW);
        assertThat(approved.getModeratedByAdmin()).isNull();
        assertThat(approved.getModeratedAt()).isNull();

        // 4. Re-approve then change fallback image URL (no gallery items) -> triggers PENDING_REVIEW
        approved.setApprovalStatus(ProductApprovalStatus.APPROVED);
        approved.setModeratedByAdmin(admin);
        approved.setModeratedAt(Instant.now());

        SellerProductResponse afterImageUrlEdit = sellerProductService.updateSellerProduct(100L, 70L, request(
                approved.getName(),
                approved.getDescription(),
                approved.getPrice(),
                approved.getCategory(),
                approved.getBrand(),
                approved.getSku(),
                "https://res.cloudinary.com/demo/image/upload/v2/replaced.jpg",
                approved.getStockQuantity(),
                true
        ));
        assertThat(afterImageUrlEdit.approvalStatus()).isEqualTo(ProductApprovalStatus.PENDING_REVIEW);
    }

    @Test
    void galleryImageMutationForSellerChecksOwnershipAndTriggersPendingReview() {
        Seller sellerA = seller(10L, 100L, SellerApprovalStatus.APPROVED, true);
        Seller sellerB = seller(20L, 200L, SellerApprovalStatus.APPROVED, true);

        Product approvedProductA = product(88L, sellerA, ProductApprovalStatus.APPROVED, true);

        // Cross-seller IDOR attempt by sellerB on product 88 must fail with 404 before any mutation
        when(productRepository.findById(88L)).thenReturn(Optional.of(approvedProductA));
        assertThatThrownBy(() -> imagePersistenceService.inspectForSellerUpload(88L, sellerB.getId()))
                .isInstanceOf(ResourceNotFoundException.class);

        when(productRepository.findByIdAndSellerIdForUpdate(88L, sellerB.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> imagePersistenceService.addUploadedImagesForSeller(
                88L,
                sellerB.getId(),
                List.of(new StoredImageResult("https://res.cloudinary.com/demo/img.jpg", "pub", "jpg", 400, 400, 1000L)),
                0
        )).isInstanceOf(ResourceNotFoundException.class);

        // Legitimate gallery upload by owning sellerA transitions APPROVED product -> PENDING_REVIEW
        when(productRepository.findByIdAndSellerIdForUpdate(88L, sellerA.getId()))
                .thenReturn(Optional.of(approvedProductA));
        when(productImageRepository.findByProductIdOrderByDisplayOrderAscIdAsc(88L)).thenReturn(List.of());
        when(productImageRepository.save(any(ProductImage.class))).thenAnswer(inv -> {
            ProductImage img = inv.getArgument(0);
            img.setId(900L);
            return img;
        });
        when(productImageRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        SellerProductResponse updated = imagePersistenceService.addUploadedImagesForSeller(
                88L,
                sellerA.getId(),
                List.of(new StoredImageResult("https://res.cloudinary.com/demo/new.jpg", "pub-2", "jpg", 400, 400, 1000L)),
                0
        );
        assertThat(updated.approvalStatus()).isEqualTo(ProductApprovalStatus.PENDING_REVIEW);
    }

    @Test
    void nonOperationalSellerAndCrossSellerDeleteOrReadAreBlockedSafely() {
        when(sellerAccountService.requireOperationalSeller(999L))
                .thenThrow(new ForbiddenOperationException("Seller account is pending admin approval."));

        assertThatThrownBy(() -> sellerProductService.createSellerProduct(999L, request(
                "Tea", "Nilgiri Tea", new BigDecimal("250.00"), "Tea", "Coonoor", "TEA-1", null, 5, true
        ))).isInstanceOf(ForbiddenOperationException.class);

        Seller sellerA = seller(10L, 100L, SellerApprovalStatus.APPROVED, true);
        when(sellerAccountService.requireOperationalSeller(100L)).thenReturn(sellerA);
        when(productRepository.findByIdAndSellerIdForUpdate(555L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> sellerProductService.permanentlyDeleteSellerProduct(100L, 555L))
                .isInstanceOf(ResourceNotFoundException.class);

        // Referenced owned product cannot be permanently deleted
        Product orderedProduct = product(556L, sellerA, ProductApprovalStatus.APPROVED, true);
        when(productRepository.findByIdAndSellerIdForUpdate(556L, 10L)).thenReturn(Optional.of(orderedProduct));
        when(orderRepository.countOrderItemReferences(556L)).thenReturn(2L);

        assertThatThrownBy(() -> sellerProductService.permanentlyDeleteSellerProduct(100L, 556L))
                .isInstanceOf(ResourceInUseException.class)
                .hasMessageContaining("Deactivate");
        verify(productRepository, never()).delete(any(Product.class));

        // Unreferenced owned product deletes cleanly and removes cloud image
        Product unreferenced = product(557L, sellerA, ProductApprovalStatus.APPROVED, false);
        ProductImage cloudImage = new ProductImage();
        cloudImage.setId(300L);
        cloudImage.setImageUrl("https://res.cloudinary.com/demo/557.jpg");
        cloudImage.setStoragePublicId("shopsphere/products/product-557/main");
        cloudImage.setDisplayOrder(0);
        cloudImage.setPrimaryImage(true);
        unreferenced.replaceImages(List.of(cloudImage));

        when(productRepository.findByIdAndSellerIdForUpdate(557L, 10L)).thenReturn(Optional.of(unreferenced));
        when(orderRepository.countOrderItemReferences(557L)).thenReturn(0L);

        ProductPermanentDeleteResponse deleteResult = sellerProductService.permanentlyDeleteSellerProduct(100L, 557L);
        assertThat(deleteResult.deleted()).isTrue();
        verify(productRepository).delete(unreferenced);
        verify(imageStorageGateway).deleteImage("shopsphere/products/product-557/main");
    }

    @Test
    void dashboardStatsReturnsAggregatedCountsFromRepository() {
        Seller sellerA = seller(10L, 100L, SellerApprovalStatus.APPROVED, true);
        when(sellerAccountService.requireReadableSeller(100L)).thenReturn(sellerA);
        SellerProductStatsProjection projection = mock(SellerProductStatsProjection.class);
        when(projection.getTotalProducts()).thenReturn(8L);
        when(projection.getLiveProducts()).thenReturn(4L);
        when(projection.getPendingReviewProducts()).thenReturn(2L);
        when(projection.getRejectedProducts()).thenReturn(1L);
        when(projection.getInactiveProducts()).thenReturn(1L);
        when(projection.getOutOfStockProducts()).thenReturn(1L);
        when(projection.getLowStockProducts()).thenReturn(2L);
        when(productRepository.aggregateStatsBySellerId(10L)).thenReturn(projection);

        SellerProductDashboardStatsResponse stats = sellerProductService.getSellerDashboardStats(100L);
        assertThat(stats.totalProducts()).isEqualTo(8L);
        assertThat(stats.liveProducts()).isEqualTo(4L);
        assertThat(stats.pendingReviewProducts()).isEqualTo(2L);
        assertThat(stats.rejectedProducts()).isEqualTo(1L);
        assertThat(stats.lowStockProducts()).isEqualTo(2L);
    }

    private static Seller seller(Long sellerId, Long userId, SellerApprovalStatus status, boolean active) {
        User u = new User();
        u.setId(userId);
        u.setFullName("Seller User " + userId);
        u.setEmail("seller" + userId + "@shopsphere.test");
        u.setRole(Role.SELLER);
        u.setActive(true);

        Seller s = new Seller();
        s.setId(sellerId);
        s.setUser(u);
        s.setShopName("Shop " + sellerId);
        s.setSlug("shop-" + sellerId);
        s.setApprovalStatus(status);
        s.setActive(active);
        s.setHouseSeller(false);
        return s;
    }

    private static Product product(Long id, Seller seller, ProductApprovalStatus approvalStatus, boolean active) {
        Product p = new Product();
        p.setId(id);
        p.setSeller(seller);
        p.setName("Product " + id);
        p.setDescription("Authentic Coimbatore product " + id);
        p.setPrice(new BigDecimal("599.00"));
        p.setCategory("Grocery");
        p.setBrand("Kovai Brand");
        p.setSku("SKU-" + id);
        p.setImageUrl("https://res.cloudinary.com/demo/image/upload/v1/p" + id + ".jpg");
        p.setStockQuantity(20);
        p.setActive(active);
        p.setApprovalStatus(approvalStatus);
        p.setCreatedAt(Instant.now());
        p.setUpdatedAt(Instant.now());
        return p;
    }

    private static ProductRequest request(
            String name,
            String desc,
            BigDecimal price,
            String category,
            String brand,
            String sku,
            String imageUrl,
            int stock,
            Boolean active
    ) {
        return new ProductRequest(name, desc, price, category, brand, sku, imageUrl, stock, active);
    }
}
