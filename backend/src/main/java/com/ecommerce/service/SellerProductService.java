package com.ecommerce.service;

import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.ProductModerationPayloads.SellerInventoryUpdateRequest;
import com.ecommerce.dto.ProductPermanentDeleteResponse;
import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.SellerProductDashboardStatsResponse;
import com.ecommerce.dto.SellerProductResponse;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductApprovalStatus;
import com.ecommerce.entity.Seller;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.ProductRepository.SellerProductStatsProjection;
import com.ecommerce.service.ImageStorageGateway.StoredImageResult;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seller-scoped product catalogue, inventory, status, deletion, and stats operations.
 * Every query and mutation derives seller identity from the authenticated user and validates
 * strict ownership before touching product records or cloud assets.
 */
@Service
@Transactional(readOnly = true)
public class SellerProductService {

    private static final Logger log = LoggerFactory.getLogger(SellerProductService.class);
    private static final int LOW_STOCK_THRESHOLD = 5;

    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final SellerAccountService sellerAccountService;
    private final ImageStorageGateway imageStorageGateway;
    private final ExternalImageUrlImporter externalImageUrlImporter;

    public SellerProductService(
            ProductRepository productRepository,
            OrderRepository orderRepository,
            SellerAccountService sellerAccountService,
            ImageStorageGateway imageStorageGateway
    ) {
        this(productRepository, orderRepository, sellerAccountService, imageStorageGateway, null);
    }

    @Autowired
    public SellerProductService(
            ProductRepository productRepository,
            OrderRepository orderRepository,
            SellerAccountService sellerAccountService,
            ImageStorageGateway imageStorageGateway,
            ExternalImageUrlImporter externalImageUrlImporter
    ) {
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.sellerAccountService = sellerAccountService;
        this.imageStorageGateway = imageStorageGateway;
        this.externalImageUrlImporter = externalImageUrlImporter;
    }

    public SellerProductDashboardStatsResponse getSellerDashboardStats(Long userId) {
        Seller seller = sellerAccountService.requireReadableSeller(userId);
        SellerProductStatsProjection stats = productRepository.aggregateStatsBySellerId(seller.getId());
        if (stats == null) {
            return new SellerProductDashboardStatsResponse(0L, 0L, 0L, 0L, 0L, 0L, 0L);
        }
        return new SellerProductDashboardStatsResponse(
                stats.getTotalProducts(),
                stats.getLiveProducts(),
                stats.getPendingReviewProducts(),
                stats.getRejectedProducts(),
                stats.getInactiveProducts(),
                stats.getOutOfStockProducts(),
                stats.getLowStockProducts()
        );
    }

    public List<String> getSellerCategories(Long userId) {
        Seller seller = sellerAccountService.requireReadableSeller(userId);
        return productRepository.findDistinctCategoriesBySellerId(seller.getId());
    }

    public PagedResponse<SellerProductResponse> getSellerProducts(
            Long userId,
            String search,
            String category,
            Boolean activeFilter,
            ProductApprovalStatus approvalStatus,
            String stockStatus,
            String sortBy,
            String sortDir,
            int page,
            int size
    ) {
        Seller seller = sellerAccountService.requireReadableSeller(userId);
        String normalizedStockStatus = normalizeStockFilter(stockStatus);
        Pageable pageable = ProductService.buildValidatedPageable(
                search, category, null, null, sortBy, sortDir, page, size
        );

        Specification<Product> spec = buildSellerFilterSpecification(
                seller.getId(),
                search,
                category,
                activeFilter,
                approvalStatus,
                normalizedStockStatus
        );

        Page<SellerProductResponse> mapped = productRepository.findAll(spec, pageable)
                .map(ProductMapper::toSellerResponse);
        return PagedResponse.from(mapped);
    }

    public SellerProductResponse getSellerProductById(Long userId, Long productId) {
        validatePositiveProductId(productId);
        Seller seller = sellerAccountService.requireReadableSeller(userId);
        Product owned = findOwnedProductOrThrow(productId, seller.getId());
        return ProductMapper.toSellerResponse(owned);
    }

    @Transactional
    public SellerProductResponse createSellerProduct(Long userId, ProductRequest request) {
        Seller seller = sellerAccountService.requireOperationalSeller(userId);
        String normalizedSku = ProductMapper.normalizeSku(request.sku());
        if (productRepository.existsBySkuIgnoreCase(normalizedSku)) {
            throw ProductService.duplicateSkuException(normalizedSku);
        }

        ImportedImageRequest imported = importExternalImageUrl(request, null);
        Product product = new Product();
        ProductMapper.applyRequest(imported.request(), product, true);
        product.setSeller(seller);
        product.markPendingReview(Instant.now());

        Product saved;
        try {
            saved = productRepository.saveAndFlush(product);
        } catch (DataIntegrityViolationException ex) {
            cleanupImportedAsset(imported.asset());
            throw ProductService.duplicateSkuException(normalizedSku, ex);
        } catch (RuntimeException ex) {
            cleanupImportedAsset(imported.asset());
            throw ex;
        }

        log.info("Seller id={} created product id={} (sku={}) with PENDING_REVIEW status.",
                seller.getId(), saved.getId(), saved.getSku());
        return ProductMapper.toSellerResponse(saved);
    }

    @Transactional
    public SellerProductResponse updateSellerProduct(Long userId, Long productId, ProductRequest request) {
        validatePositiveProductId(productId);
        Seller seller = sellerAccountService.requireOperationalSeller(userId);
        Product existing = findOwnedProductOrThrow(productId, seller.getId());

        String normalizedSku = ProductMapper.normalizeSku(request.sku());
        if (productRepository.existsBySkuIgnoreCaseAndIdNot(normalizedSku, productId)) {
            throw ProductService.duplicateSkuException(normalizedSku);
        }

        ImportedImageRequest imported = importExternalImageUrl(request, productId);
        boolean requiresReModeration = hasModeratedFieldChanges(existing, imported.request(), normalizedSku);
        ProductApprovalStatus previousStatus = existing.getApprovalStatus();

        ProductMapper.applyRequest(imported.request(), existing, false);

        if (previousStatus == ProductApprovalStatus.REJECTED
                || (previousStatus == ProductApprovalStatus.APPROVED && requiresReModeration)) {
            existing.markPendingReview(Instant.now());
            if (previousStatus == ProductApprovalStatus.APPROVED) {
                log.info("Approved product id={} (seller id={}) modified moderated fields; transitioned to PENDING_REVIEW.",
                        existing.getId(), seller.getId());
            }
        } else if (previousStatus == ProductApprovalStatus.PENDING_REVIEW) {
            existing.setSubmittedForReviewAt(Instant.now());
        }

        Product updated;
        try {
            updated = productRepository.saveAndFlush(existing);
        } catch (DataIntegrityViolationException ex) {
            cleanupImportedAsset(imported.asset());
            throw ProductService.duplicateSkuException(normalizedSku, ex);
        } catch (RuntimeException ex) {
            cleanupImportedAsset(imported.asset());
            throw ex;
        }
        return ProductMapper.toSellerResponse(updated);
    }

    @Transactional
    public SellerProductResponse updateSellerProductInventory(
            Long userId,
            Long productId,
            SellerInventoryUpdateRequest request
    ) {
        validatePositiveProductId(productId);
        Seller seller = sellerAccountService.requireOperationalSeller(userId);
        Product existing = findOwnedProductOrThrow(productId, seller.getId());

        // Price and stock updates preserve existing APPROVED status without re-moderation
        existing.setPrice(request.price());
        existing.setStockQuantity(request.stockQuantity());
        Product saved = productRepository.saveAndFlush(existing);
        return ProductMapper.toSellerResponse(saved);
    }

    @Transactional
    public SellerProductResponse updateSellerProductStatus(Long userId, Long productId, boolean active) {
        validatePositiveProductId(productId);
        Seller seller = sellerAccountService.requireOperationalSeller(userId);
        Product existing = findOwnedProductOrThrow(productId, seller.getId());

        // Deactivation/reactivation preserves existing APPROVED status (and never approves unapproved items)
        existing.setActive(active);
        Product saved = productRepository.saveAndFlush(existing);
        return ProductMapper.toSellerResponse(saved);
    }

    @Transactional
    public ProductPermanentDeleteResponse permanentlyDeleteSellerProduct(Long userId, Long productId) {
        validatePositiveProductId(productId);
        Seller seller = sellerAccountService.requireOperationalSeller(userId);
        Product locked = productRepository.findByIdAndSellerIdForUpdate(productId, seller.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + productId));

        return ProductService.deleteUnreferencedProductAndAssets(
                locked,
                orderRepository,
                productRepository,
                imageStorageGateway
        );
    }

    private Product findOwnedProductOrThrow(Long productId, Long sellerId) {
        return productRepository.findByIdAndSellerId(productId, sellerId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + productId));
    }

    private ImportedImageRequest importExternalImageUrl(ProductRequest request, Long productId) {
        if (externalImageUrlImporter == null
                || request.imageUrl() == null
                || request.imageUrl().isBlank()) {
            return new ImportedImageRequest(request, null);
        }

        StoredImageResult imported = externalImageUrlImporter.importUrl(request.imageUrl(), productId);
        if (imported == null || imported.url() == null || imported.url().isBlank()) {
            return new ImportedImageRequest(request, null);
        }

        ProductRequest importedRequest = new ProductRequest(
                request.name(),
                request.description(),
                request.price(),
                request.category(),
                request.brand(),
                request.sku(),
                imported.url(),
                request.stockQuantity(),
                request.active()
        );
        return new ImportedImageRequest(importedRequest, imported);
    }

    private void cleanupImportedAsset(StoredImageResult asset) {
        if (asset == null
                || asset.storagePublicId() == null
                || asset.storagePublicId().isBlank()
                || imageStorageGateway == null) {
            return;
        }
        try {
            imageStorageGateway.deleteImage(asset.storagePublicId());
        } catch (RuntimeException ex) {
            log.warn("Unable to clean up imported product image publicId={}: {}", asset.storagePublicId(), ex.getMessage());
        }
    }

    private record ImportedImageRequest(ProductRequest request, StoredImageResult asset) {
    }

    private static boolean hasModeratedFieldChanges(
            Product existing,
            ProductRequest request,
            String normalizedSku
    ) {
        if (!Objects.equals(trimSafe(existing.getName()), request.name().trim())
                || !Objects.equals(trimSafe(existing.getDescription()), request.description().trim())
                || !Objects.equals(trimSafe(existing.getCategory()), request.category().trim())
                || !Objects.equals(trimSafe(existing.getBrand()), request.brand().trim())
                || !Objects.equals(existing.getSku(), normalizedSku)) {
            return true;
        }
        boolean hasGallery = existing.getImages() != null && !existing.getImages().isEmpty();
        if (!hasGallery) {
            return !Objects.equals(
                    ProductMapper.normalizeOptionalUrl(existing.getImageUrl()),
                    ProductMapper.normalizeOptionalUrl(request.imageUrl())
            );
        }
        return false;
    }

    private static Specification<Product> buildSellerFilterSpecification(
            Long sellerId,
            String search,
            String category,
            Boolean activeFilter,
            ProductApprovalStatus approvalStatus,
            String stockStatus
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("seller").get("id"), sellerId));

            if (activeFilter != null) {
                predicates.add(cb.equal(root.get("active"), activeFilter));
            }
            if (approvalStatus != null) {
                predicates.add(cb.equal(root.get("approvalStatus"), approvalStatus));
            }
            if ("OUT_OF_STOCK".equals(stockStatus)) {
                predicates.add(cb.lessThanOrEqualTo(root.get("stockQuantity"), 0));
            } else if ("LOW_STOCK".equals(stockStatus)) {
                predicates.add(cb.greaterThan(root.get("stockQuantity"), 0));
                predicates.add(cb.lessThanOrEqualTo(root.get("stockQuantity"), LOW_STOCK_THRESHOLD));
            } else if ("IN_STOCK".equals(stockStatus)) {
                predicates.add(cb.greaterThan(root.get("stockQuantity"), 0));
            }

            ProductService.addSearchAndCategoryPredicates(root, cb, predicates, search, category);
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String normalizeStockFilter(String stockStatus) {
        if (stockStatus == null || stockStatus.isBlank() || "ALL".equalsIgnoreCase(stockStatus.trim())) {
            return null;
        }
        String upper = stockStatus.trim().toUpperCase(Locale.ROOT);
        if (!"OUT_OF_STOCK".equals(upper) && !"LOW_STOCK".equals(upper) && !"IN_STOCK".equals(upper)) {
            throw new BadRequestException("Unsupported stockStatus filter: " + stockStatus);
        }
        return upper;
    }

    private static void validatePositiveProductId(Long productId) {
        if (productId == null || productId <= 0) {
            throw new BadRequestException("Product ID must be a positive number.");
        }
    }

    private static String trimSafe(String value) {
        return value == null ? null : value.trim();
    }
}
