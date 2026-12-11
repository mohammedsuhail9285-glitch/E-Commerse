package com.ecommerce.service;

import com.ecommerce.dto.CreateProductReviewRequest;
import com.ecommerce.dto.EligibleReviewPurchaseResponse;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.ProductReviewResponse;
import com.ecommerce.dto.ReviewModerationRequest;
import com.ecommerce.dto.UpdateProductReviewRequest;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.ProductReview;
import com.ecommerce.entity.ProductReviewStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.OrderItemRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.ProductReviewRepository;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProductReviewService {

    private static final int MAX_PAGE_SIZE = 50;

    private final ProductReviewRepository reviews;
    private final OrderItemRepository orderItems;
    private final ProductRepository products;
    private final SellerAccountService sellerAccounts;
    private final UserRepository users;
    private final NotificationService notifications;

    public ProductReviewService(
            ProductReviewRepository reviews,
            OrderItemRepository orderItems,
            ProductRepository products,
            SellerAccountService sellerAccounts,
            UserRepository users,
            NotificationService notifications
    ) {
        this.reviews = reviews;
        this.orderItems = orderItems;
        this.products = products;
        this.sellerAccounts = sellerAccounts;
        this.users = users;
        this.notifications = notifications;
    }

    public PagedResponse<ProductReviewResponse> publicReviews(Long productId, int page, int size) {
        validatePage(page, size);
        products.findById(productId)
                .filter(com.ecommerce.entity.Product::isStorefrontVisible)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found."));
        return PagedResponse.from(reviews.findByProductIdAndStatusOrderByCreatedAtDesc(
                productId, ProductReviewStatus.APPROVED, pageable(page, size))
                .map(review -> response(review, false)));
    }

    public List<EligibleReviewPurchaseResponse> eligiblePurchases(Long customerId) {
        return orderItems.findReviewEligiblePurchases(customerId, OrderStatus.DELIVERED)
                .stream()
                .map(item -> new EligibleReviewPurchaseResponse(
                        item.getId(),
                        item.getProduct().getId(),
                        item.getProductName(),
                        item.getSellerName(),
                        item.getSellerOrder().getDeliveredAt()
                ))
                .toList();
    }

    public PagedResponse<ProductReviewResponse> myReviews(Long customerId, int page, int size) {
        validatePage(page, size);
        return PagedResponse.from(reviews.findByCustomerIdAndStatusNotOrderByUpdatedAtDesc(
                customerId, ProductReviewStatus.DELETED, pageable(page, size))
                .map(review -> response(review, true)));
    }

    public PagedResponse<ProductReviewResponse> sellerReviews(Long sellerUserId, int page, int size) {
        validatePage(page, size);
        Long sellerId = sellerAccounts.requireReadableSeller(sellerUserId).getId();
        return PagedResponse.from(reviews.findBySellerIdOrderByCreatedAtDesc(sellerId, pageable(page, size))
                .map(review -> response(review, false)));
    }

    public PagedResponse<ProductReviewResponse> adminReviews(ProductReviewStatus status, int page, int size) {
        validatePage(page, size);
        var result = status == null
                ? reviews.findAllByOrderByCreatedAtDesc(pageable(page, size))
                : reviews.findByStatusOrderByCreatedAtAsc(status, pageable(page, size));
        return PagedResponse.from(result.map(review -> response(review, true)));
    }

    @Transactional
    public ProductReviewResponse create(Long customerId, CreateProductReviewRequest request) {
        User customer = activeUser(customerId, Role.CUSTOMER);
        OrderItem purchase = orderItems.findDeliveredPurchase(
                        request.orderItemId(), customerId, OrderStatus.DELIVERED)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "A delivered purchase belonging to this customer is required to review this product."));
        if (reviews.existsByOrderItemId(purchase.getId())) {
            throw new DuplicateResourceException("This delivered purchase has already been reviewed.");
        }

        ProductReview review = new ProductReview(
                purchase.getProduct(),
                purchase.getSeller(),
                customer,
                purchase,
                request.rating(),
                request.title().trim(),
                request.body().trim()
        );
        ProductReview saved;
        try {
            saved = reviews.saveAndFlush(review);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("This delivered purchase has already been reviewed.", ex);
        }
        notifications.reviewSubmitted(saved);
        return response(saved, true);
    }

    @Transactional
    public ProductReviewResponse update(Long reviewId, Long customerId, UpdateProductReviewRequest request) {
        ProductReview review = ownedReview(reviewId, customerId);
        review.edit(request.rating(), request.title().trim(), request.body().trim());
        ProductReview saved = reviews.saveAndFlush(review);
        notifications.reviewSubmitted(saved);
        return response(saved, true);
    }

    @Transactional
    public void delete(Long reviewId, Long customerId) {
        ProductReview review = ownedReview(reviewId, customerId);
        review.deleteByCustomer();
        reviews.save(review);
    }

    @Transactional
    public ProductReviewResponse approve(Long reviewId, Long adminId) {
        return moderate(reviewId, adminId, ProductReviewStatus.APPROVED, null);
    }

    @Transactional
    public ProductReviewResponse reject(Long reviewId, Long adminId, ReviewModerationRequest request) {
        String note = request == null || request.note() == null ? null : request.note().trim();
        return moderate(reviewId, adminId, ProductReviewStatus.REJECTED, note);
    }

    private ProductReviewResponse moderate(Long reviewId, Long adminId, ProductReviewStatus status, String note) {
        User admin = activeUser(adminId, Role.ADMIN);
        ProductReview review = reviews.findWithDetailsById(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found."));
        review.moderate(admin, status, note, Instant.now());
        ProductReview saved = reviews.saveAndFlush(review);
        notifications.reviewModerated(saved, status);
        return response(saved, true);
    }

    private ProductReview ownedReview(Long reviewId, Long customerId) {
        ProductReview review = reviews.findWithDetailsById(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found."));
        if (!review.getCustomer().getId().equals(customerId)) {
            throw new ResourceNotFoundException("Review not found.");
        }
        return review;
    }

    private User activeUser(Long userId, Role requiredRole) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
        if (!Boolean.TRUE.equals(user.getActive()) || user.getRole() != requiredRole) {
            throw new ForbiddenOperationException("An active " + requiredRole.name().toLowerCase() + " account is required.");
        }
        return user;
    }

    private ProductReviewResponse response(ProductReview review, boolean includePrivateDetails) {
        return new ProductReviewResponse(
                review.getId(),
                review.getProduct().getId(),
                includePrivateDetails ? review.getOrderItem().getId() : null,
                review.getProduct().getName(),
                includePrivateDetails ? review.getCustomer().getFullName() : "Verified purchaser",
                review.getRating(),
                review.getTitle(),
                review.getBody(),
                review.getStatus(),
                includePrivateDetails ? review.getModerationNote() : null,
                true,
                review.getCreatedAt(),
                review.getUpdatedAt(),
                review.getModeratedAt()
        );
    }

    private static PageRequest pageable(int page, int size) {
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
    }
}
