package com.ecommerce.service;

import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.ProductPermanentDeleteResponse;
import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.entity.Product;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ResourceInUseException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.ProductRepository;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business logic for managing products, search, filtering, sorting, and soft deactivation.
 */
@Service
@Transactional(readOnly = true)
public class ProductService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "createdAt", "updatedAt", "price", "name", "stockQuantity"
    );
    private static final int MAX_PAGE_SIZE = 50;

    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;

    public ProductService(ProductRepository productRepository, OrderRepository orderRepository) {
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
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
        if (page < 0) {
            throw new BadRequestException("Page index must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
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

        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, resolvedSortField));
        Specification<Product> spec = buildFilterSpecification(search, category, activeFilter, includeInactive);

        Page<ProductResponse> mappedPage = productRepository.findAll(spec, pageable)
                .map(ProductMapper::toResponse);

        return PagedResponse.from(mappedPage);
    }

    /**
     * Retrieves a single product by ID. Inactive products are hidden unless includeInactive is true.
     */
    public ProductResponse getProductById(Long id, boolean includeInactive) {
        Product product = findProductOrThrow(id);
        if (!includeInactive && !Boolean.TRUE.equals(product.getActive())) {
            throw new ResourceNotFoundException("Product not found with id: " + id);
        }
        return ProductMapper.toResponse(product);
    }

    /**
     * Creates a new product after enforcing normalized SKU uniqueness.
     */
    @Transactional
    public ProductResponse createProduct(ProductRequest request) {
        String normalizedSku = ProductMapper.normalizeSku(request.sku());
        if (productRepository.existsBySkuIgnoreCase(normalizedSku)) {
            throw new DuplicateResourceException("A product with SKU '" + normalizedSku + "' already exists.");
        }

        Product product = new Product();
        ProductMapper.applyRequest(request, product, true);
        Product saved = productRepository.save(product);
        return ProductMapper.toResponse(saved);
    }

    /**
     * Updates an existing product after validating SKU uniqueness against other products.
     */
    @Transactional
    public ProductResponse updateProduct(Long id, ProductRequest request) {
        Product existing = findProductOrThrow(id);
        String normalizedSku = ProductMapper.normalizeSku(request.sku());
        if (productRepository.existsBySkuIgnoreCaseAndIdNot(normalizedSku, id)) {
            throw new DuplicateResourceException("A product with SKU '" + normalizedSku + "' already exists.");
        }

        ProductMapper.applyRequest(request, existing, false);
        Product updated = productRepository.save(existing);
        return ProductMapper.toResponse(updated);
    }

    /**
     * Soft-deletes a product by marking {@code active = false}.
     */
    @Transactional
    public ProductResponse deactivateProduct(Long id) {
        Product existing = findProductOrThrow(id);
        existing.setActive(Boolean.FALSE);
        Product saved = productRepository.save(existing);
        return ProductMapper.toResponse(saved);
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

        if (orderRepository.countOrderItemReferences(id) > 0) {
            throw new ResourceInUseException(buildOrderReferenceConflictMessage(existing));
        }

        try {
            productRepository.delete(existing);
            productRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new ResourceInUseException(buildOrderReferenceConflictMessage(existing), ex);
        }

        return new ProductPermanentDeleteResponse(
                true,
                existing.getId(),
                existing.getName(),
                existing.getSku(),
                "Product \"" + existing.getName() + "\" (" + existing.getSku() + ") was permanently deleted."
        );
    }

    private static String buildOrderReferenceConflictMessage(Product existing) {
        return "Cannot permanently delete \"" + existing.getName() + "\" (" + existing.getSku()
                + ") because it is referenced by existing customer orders. Deactivate the product instead to hide it from the catalogue while preserving order history.";
    }

    /**
     * Lists distinct product categories ordered alphabetically.
     */
    public List<String> getCategories(boolean includeInactive) {
        return includeInactive
                ? productRepository.findAllDistinctCategories()
                : productRepository.findDistinctActiveCategories();
    }

    private Product findProductOrThrow(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + id));
    }

    private Specification<Product> buildFilterSpecification(
            String search,
            String category,
            Boolean activeFilter,
            boolean includeInactive
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (!includeInactive) {
                predicates.add(cb.isTrue(root.get("active")));
            } else if (activeFilter != null) {
                predicates.add(cb.equal(root.get("active"), activeFilter));
            }

            if (category != null && !category.isBlank() && !"ALL".equalsIgnoreCase(category.trim())) {
                predicates.add(
                        cb.equal(cb.lower(root.get("category")), category.trim().toLowerCase(Locale.ROOT))
                );
            }

            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                Predicate nameMatch = cb.like(cb.lower(root.get("name")), pattern);
                Predicate brandMatch = cb.like(cb.lower(root.get("brand")), pattern);
                Predicate skuMatch = cb.like(cb.lower(root.get("sku")), pattern);
                Predicate categoryMatch = cb.like(cb.lower(root.get("category")), pattern);
                predicates.add(cb.or(nameMatch, brandMatch, skuMatch, categoryMatch));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static Sort.Direction throwInvalidDirection(String sortDir) {
        throw new BadRequestException("Unsupported sortDir value: " + sortDir + ". Use 'asc' or 'desc'.");
    }
}
