package com.ecommerce.repository;

import com.ecommerce.entity.ProductReview;
import com.ecommerce.entity.ProductReviewStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductReviewRepository extends JpaRepository<ProductReview, Long> {

    interface RatingSummaryProjection {
        Long getProductId();
        Double getAverageRating();
        Long getReviewCount();
    }

    interface ProductReviewStatusCountProjection {
        ProductReviewStatus getStatus();
        Long getTotal();
    }

    boolean existsByOrderItemId(Long orderItemId);

    @EntityGraph(attributePaths = {"customer", "product", "seller", "orderItem"})
    @Query("SELECT review FROM ProductReview review WHERE review.id = :id")
    Optional<ProductReview> findWithDetailsById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"customer", "product", "seller", "orderItem"})
    Page<ProductReview> findByProductIdAndStatusOrderByCreatedAtDesc(
            Long productId, ProductReviewStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"customer", "product", "seller", "orderItem"})
    Page<ProductReview> findByCustomerIdAndStatusNotOrderByUpdatedAtDesc(
            Long customerId, ProductReviewStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"customer", "product", "seller", "orderItem"})
    Page<ProductReview> findBySellerIdOrderByCreatedAtDesc(Long sellerId, Pageable pageable);

    @EntityGraph(attributePaths = {"customer", "product", "seller", "orderItem"})
    Page<ProductReview> findByStatusOrderByCreatedAtAsc(
            ProductReviewStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"customer", "product", "seller", "orderItem"})
    Page<ProductReview> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Query("""
            SELECT review.product.id AS productId,
                   AVG(review.rating) AS averageRating,
                   COUNT(review.id) AS reviewCount
            FROM ProductReview review
            WHERE review.status = com.ecommerce.entity.ProductReviewStatus.APPROVED
              AND review.product.id IN :productIds
            GROUP BY review.product.id
            """)
    List<RatingSummaryProjection> findRatingSummariesByProductIds(
            @Param("productIds") Collection<Long> productIds);

    @Query("SELECT review.status AS status, COUNT(review.id) AS total FROM ProductReview review GROUP BY review.status")
    List<ProductReviewStatusCountProjection> countByStatus();
}
