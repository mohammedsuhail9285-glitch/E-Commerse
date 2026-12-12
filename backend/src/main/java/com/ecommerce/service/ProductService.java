package com.ecommerce.service;

import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.ProductPermanentDeleteResponse;
import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductApprovalStatus;
import com.ecommerce.entity.ProductImage;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ResourceInUseException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.ProductReviewRepository;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.service.ImageStorageGateway.StoredImageResult;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business logic for managing public storefront products, search/filtering, and admin catalog operations.
 */
@Service
@Transactional(readOnly = true)
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "featured", "createdAt", "updatedAt", "price", "name", "stockQuantity"
    );
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_SEARCH_LENGTH = 120;
    private static final int MAX_CATEGORY_LENGTH = 80;

    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final ImageStorageGateway imageStorageGateway;
    private final SellerRepository sellerRepository;
    private final ProductReviewRepository reviewRepository;
    private final ExternalImageUrlImporter externalImageUrlImporter;

    public ProductService(ProductRepository productRepository, OrderRepository orderRepository) {
        this(productRepository, orderRepository, null, null, null, null);
    }

    public ProductService(
            ProductRepository productRepository,
            OrderRepository orderRepository,
            ImageStorageGateway imageStorageGateway
    ) {
        this(productRepository, orderRepository, imageStorageGateway, null, null, null);
    }

    public ProductService(
            ProductRepository productRepository,
            OrderRepository orderRepository,
            ImageStorageGateway imageStorageGateway,
            SellerRepository sellerRepository
    ) {
        this(productRepository, orderRepository, imageStorageGateway, sellerRepository, null, null);
    }

    public ProductService(
            ProductRepository productRepository,
            OrderRepository orderRepository,
            ImageStorageGateway imageStorageGateway,
            SellerRepository sellerRepository,
            ProductReviewRepository reviewRepository
    ) {
        this(productRepository, orderRepository, imageStorageGateway, sellerRepository, reviewRepository, null);
    }

    @Autowired
    public ProductService(
            ProductRepository productRepository,
            OrderRepository orderRepository,
            ImageStorageGateway imageStorageGateway,
            SellerRepository sellerRepository,
            ProductReviewRepository reviewRepository,
            ExternalImageUrlImporter externalImageUrlImporter
    ) {
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.imageStorageGateway = imageStorageGateway;
        this.sellerRepository = sellerRepository;
        this.reviewRepository = reviewRepository;
        this.externalImageUrlImporter = externalImageUrlImporter;
    }

    /**
     * Retrieves paginated products filtered by search query, category, and active status.
     */
    public PagedResponse<ProductResponse> getProducts(
            String search,
            String category,
            Boolean activeFilter,
            boolean includeInactive,
            String sortBy,
            String sortDir,
            int page,
            int size
    ) {
        return getProducts(
                search, category, null, null, activeFilter, includeInactive, sortBy, sortDir, page, size
        );
    }

    /**
     * Retrieves paginated products filtered by search query, category, price bounds, and active status.
     */
    public PagedResponse<ProductResponse> getProducts(
            String search,
            String category,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean activeFilter,
            boolean includeInactive,
            String sortBy,
            String sortDir,
            int page,
            int size
    ) {
        Pageable pageable = buildValidatedPageable(
                search, category, minPrice, maxPrice, sortBy, sortDir, page, size
        );
        Specification<Product> spec = buildFilterSpecification(
                search, category, minPrice, maxPrice, activeFilter, includeInactive
        );

        Page<Product> productPage = productRepository.findAll(spec, pageable);
        Map<Long, RatingSummary> summaries = ratingSummaries(productPage.getContent());
        Page<ProductResponse> mappedPage = productPage.map(product -> toResponse(product, summaries));

        return PagedResponse.from(mappedPage);
    }

    /**
     * Retrieves a single product by ID. Hidden, unapproved, or non-operational-seller products
     * remain inaccessible to the public unless includeInactive (admin scope) is true.
     */
    public ProductResponse getProductById(Long id, boolean includeInactive) {
        Product product = findProductOrThrow(id);
        if (!includeInactive && !product.isStorefrontVisible()) {
            throw new ResourceNotFoundException("Product not found with id: " + id);
        }
        return toResponse(product, ratingSummaries(List.of(product)));
    }

    /**
     * Retrieves live, approved, operational-seller products for a bounded list of IDs in a single batch query.
     */
    public List<ProductResponse> getProductsByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<Long> uniqueIds = ids.stream()
                .filter(id -> id != null && id > 0)
                .collect(Collectors.collectingAndThen(
                        Collectors.toCollection(LinkedHashSet::new),
                        List::copyOf
                ));
        if (uniqueIds.isEmpty()) {
            return List.of();
        }
        if (uniqueIds.size() > MAX_PAGE_SIZE) {
            throw new BadRequestException("Cannot fetch more than " + MAX_PAGE_SIZE + " products in one batch.");
        }

        List<Product> visibleProducts = productRepository.findStorefrontVisibleByIdIn(uniqueIds).stream()
                .filter(Product::isStorefrontVisible)
                .toList();
        Map<Long, RatingSummary> summaries = ratingSummaries(visibleProducts);
        Map<Long, ProductResponse> byId = visibleProducts.stream()
                .collect(Collectors.toMap(
                        Product::getId,
                        product -> toResponse(product, summaries),
                        (first, second) -> first
                ));

        List<ProductResponse> ordered = new ArrayList<>(byId.size());
        for (Long id : uniqueIds) {
            ProductResponse match = byId.get(id);
            if (match != null) {
                ordered.add(match);
            }
        }
        return ordered;
    }

    /**
     * Creates a new house-seller product as an administrator after enforcing normalized SKU uniqueness.
     */
    @Transactional
    public ProductResponse createProduct(ProductRequest request) {
        String normalizedSku = ProductMapper.normalizeSku(request.sku());
        if (productRepository.existsBySkuIgnoreCase(normalizedSku)) {
            throw duplicateSkuException(normalizedSku);
        }

        ImportedImageRequest imported = importExternalImageUrl(request, null);

        Product product = new Product();
        ProductMapper.applyRequest(imported.request(), product, true);
        if (sellerRepository != null) {
            product.setSeller(sellerRepository.resolveDefaultHouseSeller());
        }
        product.setApprovalStatus(ProductApprovalStatus.APPROVED);
        product.setModeratedAt(Instant.now());

        Product saved;
        try {
            saved = productRepository.save(product);
        } catch (DataIntegrityViolationException ex) {
            cleanupImportedAsset(imported.asset());
            throw duplicateSkuException(normalizedSku, ex);
        } catch (RuntimeException ex) {
            cleanupImportedAsset(imported.asset());
            throw ex;
        }
        return toResponse(saved, ratingSummaries(List.of(saved)));
    }

    /**
     * Updates an existing product as an administrator after validating SKU uniqueness.
     */
    @Transactional
    public ProductResponse updateProduct(Long id, ProductRequest request) {
        Product existing = findProductOrThrow(id);
        String normalizedSku = ProductMapper.normalizeSku(request.sku());
        if (productRepository.existsBySkuIgnoreCaseAndIdNot(normalizedSku, id)) {
            throw duplicateSkuException(normalizedSku);
        }

        ImportedImageRequest imported = importExternalImageUrl(request, id);
        ProductMapper.applyRequest(imported.request(), existing, false);
        Product updated;
        try {
            updated = productRepository.save(existing);
        } catch (DataIntegrityViolationException ex) {
            cleanupImportedAsset(imported.asset());
            throw duplicateSkuException(normalizedSku, ex);
        } catch (RuntimeException ex) {
            cleanupImportedAsset(imported.asset());
            throw ex;
        }
        return toResponse(updated, ratingSummaries(List.of(updated)));
    }

    /**
     * Soft-deletes a product by marking {@code active = false}.
     */
    @Transactional
    public ProductResponse deactivateProduct(Long id) {
        Product existing = findProductOrThrow(id);
        existing.setActive(Boolean.FALSE);
        Product saved = productRepository.save(existing);
        return toResponse(saved, ratingSummaries(List.of(saved)));
    }

    /**
     * Permanently deletes a product only when no customer order items reference it.
     */
    @Transactional
    public ProductPermanentDeleteResponse permanentlyDeleteProduct(Long id) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Product ID must be a positive number.");
        }

        Product existing = productRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + id));

        return deleteUnreferencedProductAndAssets(
                existing,
                orderRepository,
                productRepository,
                imageStorageGateway
        );
    }

    /**
     * Lists distinct product categories ordered alphabetically.
     */
    public List<String> getCategories(boolean includeInactive) {
        return includeInactive
                ? productRepository.findAllDistinctCategories()
                : productRepository.findDistinctActiveCategories();
    }

    static ProductPermanentDeleteResponse deleteUnreferencedProductAndAssets(
            Product existing,
            OrderRepository orderRepository,
            ProductRepository productRepository,
            ImageStorageGateway imageStorageGateway
    ) {
        Long id = existing.getId();
        if (orderRepository.countOrderItemReferences(id) > 0) {
            throw new ResourceInUseException(buildOrderReferenceConflictMessage(existing));
        }

        List<String> cloudPublicIds = existing.getImages().stream()
                .map(ProductImage::getStoragePublicId)
                .filter(publicId -> publicId != null && !publicId.isBlank())
                .distinct()
                .toList();

        try {
            productRepository.delete(existing);
            productRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new ResourceInUseException(buildOrderReferenceConflictMessage(existing), ex);
        }

        if (imageStorageGateway != null) {
            for (String publicId : cloudPublicIds) {
                try {
                    imageStorageGateway.deleteImage(publicId);
                } catch (RuntimeException ex) {
                    log.warn("Failed to clean up cloud asset publicId={} after deleting product id={}: {}",
                            publicId, id, ex.getMessage());
                }
            }
        }

        return new ProductPermanentDeleteResponse(
                true,
                existing.getId(),
                existing.getName(),
                existing.getSku(),
                "Product \"" + existing.getName() + "\" (" + existing.getSku() + ") was permanently deleted."
        );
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

    static Pageable buildValidatedPageable(
            String search,
            String category,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String sortBy,
            String sortDir,
            int page,
            int size
    ) {
        if (page < 0) {
            throw new BadRequestException("Page index must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
        if (search != null && search.trim().length() > MAX_SEARCH_LENGTH) {
            throw new BadRequestException("Search query must not exceed " + MAX_SEARCH_LENGTH + " characters.");
        }
        if (category != null && category.trim().length() > MAX_CATEGORY_LENGTH) {
            throw new BadRequestException("Category filter must not exceed " + MAX_CATEGORY_LENGTH + " characters.");
        }
        if (minPrice != null && minPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("Minimum price cannot be negative.");
        }
        if (maxPrice != null && maxPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("Maximum price cannot be negative.");
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new BadRequestException("Minimum price cannot exceed maximum price.");
        }

        String resolvedSortField = (sortBy == null || sortBy.isBlank()) ? "createdAt" : sortBy.trim();
        if (!ALLOWED_SORT_FIELDS.contains(resolvedSortField)) {
            throw new BadRequestException("Unsupported sortBy field: " + resolvedSortField);
        }

        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir)
                ? Sort.Direction.ASC
                : ("desc".equalsIgnoreCase(sortDir) || sortDir == null || sortDir.isBlank())
                        ? Sort.Direction.DESC
                        : throwInvalidDirection(sortDir);

        Sort sort = "featured".equals(resolvedSortField)
                ? Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id"))
                : Sort.by(direction, resolvedSortField).and(Sort.by(Sort.Direction.ASC, "id"));

        return PageRequest.of(page, size, sort);
    }

    static void addSearchAndCategoryPredicates(
            Root<Product> root,
            CriteriaBuilder cb,
            List<Predicate> predicates,
            String search,
            String category
    ) {
        if (category != null && !category.isBlank() && !"ALL".equalsIgnoreCase(category.trim())) {
            predicates.add(
                    cb.equal(cb.lower(root.get("category")), category.trim().toLowerCase(Locale.ROOT))
            );
        }

        if (search != null && !search.isBlank()) {
            String pattern = "%" + escapeLikePattern(search.trim().toLowerCase(Locale.ROOT)) + "%";
            Predicate nameMatch = cb.like(cb.lower(root.get("name")), pattern, '\\');
            Predicate descriptionMatch = cb.like(cb.lower(root.get("description")), pattern, '\\');
            Predicate brandMatch = cb.like(cb.lower(root.get("brand")), pattern, '\\');
            Predicate skuMatch = cb.like(cb.lower(root.get("sku")), pattern, '\\');
            Predicate categoryMatch = cb.like(cb.lower(root.get("category")), pattern, '\\');
            predicates.add(cb.or(nameMatch, descriptionMatch, brandMatch, skuMatch, categoryMatch));
        }
    }

    static DuplicateResourceException duplicateSkuException(String normalizedSku) {
        return new DuplicateResourceException(
                "A product with SKU '" + normalizedSku + "' already exists. Please choose a unique SKU."
        );
    }

    static DuplicateResourceException duplicateSkuException(String normalizedSku, Throwable cause) {
        return new DuplicateResourceException(
                "A product with SKU '" + normalizedSku + "' already exists. Please choose a unique SKU.",
                cause
        );
    }

    private static String buildOrderReferenceConflictMessage(Product existing) {
        return "Cannot permanently delete \"" + existing.getName() + "\" (" + existing.getSku()
                + ") because it is referenced by existing customer orders. Deactivate the product instead to hide it from the catalogue while preserving order history.";
    }

    private Product findProductOrThrow(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + id));
    }

    private Map<Long, RatingSummary> ratingSummaries(Collection<Product> products) {
        if (reviewRepository == null || products.isEmpty()) {
            return Map.of();
        }
        List<Long> productIds = products.stream().map(Product::getId).filter(id -> id != null).toList();
        if (productIds.isEmpty()) {
            return Map.of();
        }
        return reviewRepository.findRatingSummariesByProductIds(productIds).stream()
                .collect(Collectors.toMap(
                        ProductReviewRepository.RatingSummaryProjection::getProductId,
                        summary -> new RatingSummary(
                                summary.getAverageRating() == null
                                        ? BigDecimal.ZERO
                                        : BigDecimal.valueOf(summary.getAverageRating())
                                                .setScale(2, RoundingMode.HALF_UP),
                                summary.getReviewCount() == null ? 0L : summary.getReviewCount()
                        )
                ));
    }

    private static ProductResponse toResponse(Product product, Map<Long, RatingSummary> summaries) {
        RatingSummary summary = summaries.getOrDefault(product.getId(), RatingSummary.EMPTY);
        return ProductMapper.toResponse(product, summary.averageRating(), summary.reviewCount());
    }

    private record RatingSummary(BigDecimal averageRating, long reviewCount) {
        private static final RatingSummary EMPTY = new RatingSummary(BigDecimal.ZERO, 0L);
    }

    Specification<Product> buildFilterSpecification(
            String search,
            String category,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean activeFilter,
            boolean includeInactive
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (!includeInactive) {
                predicates.add(cb.isTrue(root.get("active")));
                predicates.add(cb.equal(root.get("approvalStatus"), ProductApprovalStatus.APPROVED));
                Join<Object, Object> seller = root.join("seller", JoinType.INNER);
                predicates.add(cb.equal(seller.get("approvalStatus"), SellerApprovalStatus.APPROVED));
                predicates.add(cb.isTrue(seller.get("active")));
                Join<Object, Object> sellerUser = seller.join("user", JoinType.LEFT);
                predicates.add(cb.or(cb.isNull(sellerUser.get("id")), cb.isTrue(sellerUser.get("active"))));
            } else if (activeFilter != null) {
                predicates.add(cb.equal(root.get("active"), activeFilter));
            }

            addSearchAndCategoryPredicates(root, cb, predicates, search, category);

            if (minPrice != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("price"), minPrice));
            }

            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("price"), maxPrice));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    static String escapeLikePattern(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private static Sort.Direction throwInvalidDirection(String sortDir) {
        throw new BadRequestException("Unsupported sortDir value: " + sortDir + ". Use 'asc' or 'desc'.");
    }
}
