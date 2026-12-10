package com.ecommerce.service;

import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.SellerProductResponse;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductApprovalStatus;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrative service for moderating marketplace seller products, reviewing pending listings,
 * and querying all products by seller, active state, and approval status.
 */
@Service
@Transactional(readOnly = true)
public class AdminProductModerationService {

    private static final Logger log = LoggerFactory.getLogger(AdminProductModerationService.class);

    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    public AdminProductModerationService(
            ProductRepository productRepository,
            UserRepository userRepository
    ) {
        this.productRepository = productRepository;
        this.userRepository = userRepository;
    }

    public PagedResponse<SellerProductResponse> getAdminProducts(
            String search,
            String category,
            Long sellerId,
            ProductApprovalStatus approvalStatus,
            Boolean activeFilter,
            String sortBy,
            String sortDir,
            int page,
            int size
    ) {
        Pageable pageable = ProductService.buildValidatedPageable(
                search, category, null, null, sortBy, sortDir, page, size
        );
        if (sellerId != null && sellerId <= 0) {
            throw new BadRequestException("Seller ID filter must be a positive number.");
        }

        Specification<Product> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (sellerId != null) {
                predicates.add(cb.equal(root.get("seller").get("id"), sellerId));
            }
            if (approvalStatus != null) {
                predicates.add(cb.equal(root.get("approvalStatus"), approvalStatus));
            }
            if (activeFilter != null) {
                predicates.add(cb.equal(root.get("active"), activeFilter));
            }
            ProductService.addSearchAndCategoryPredicates(root, cb, predicates, search, category);
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<SellerProductResponse> mapped = productRepository.findAll(spec, pageable)
                .map(ProductMapper::toSellerResponse);
        return PagedResponse.from(mapped);
    }

    public SellerProductResponse getAdminProductById(Long productId) {
        Product product = findProductOrThrow(productId);
        return ProductMapper.toSellerResponse(product);
    }

    @Transactional
    public SellerProductResponse approveProduct(Long productId, String adminEmail) {
        Product product = findProductOrThrow(productId);
        User admin = loadAdminActor(adminEmail);

        product.setApprovalStatus(ProductApprovalStatus.APPROVED);
        product.setModerationReason(null);
        product.setModeratedByAdmin(admin);
        product.setModeratedAt(Instant.now());

        Product saved = productRepository.saveAndFlush(product);
        log.info("Admin id={} approved product id={} (sku={}).",
                admin != null ? admin.getId() : null, saved.getId(), saved.getSku());
        return ProductMapper.toSellerResponse(saved);
    }

    @Transactional
    public SellerProductResponse rejectProduct(Long productId, String adminEmail, String reason) {
        Product product = findProductOrThrow(productId);
        String trimmedReason = reason == null ? "" : reason.trim();
        if (trimmedReason.length() < 5) {
            throw new BadRequestException("A clear rejection reason (at least 5 characters) is required.");
        }

        User admin = loadAdminActor(adminEmail);
        product.setApprovalStatus(ProductApprovalStatus.REJECTED);
        product.setModerationReason(trimmedReason);
        product.setModeratedByAdmin(admin);
        product.setModeratedAt(Instant.now());

        Product saved = productRepository.saveAndFlush(product);
        log.info("Admin id={} rejected product id={} (sku={}).",
                admin != null ? admin.getId() : null, saved.getId(), saved.getSku());
        return ProductMapper.toSellerResponse(saved);
    }

    private Product findProductOrThrow(Long productId) {
        if (productId == null || productId <= 0) {
            throw new BadRequestException("Product ID must be a positive number.");
        }
        return productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + productId));
    }

    private User loadAdminActor(String adminEmail) {
        if (adminEmail == null || adminEmail.isBlank()) {
            return null;
        }
        return userRepository.findByEmailIgnoreCase(adminEmail.trim().toLowerCase(Locale.ROOT)).orElse(null);
    }
}
