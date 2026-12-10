package com.ecommerce.repository;

import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductApprovalStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for {@link Product} entities.
 */
public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    interface SellerProductStatsProjection {
        long getTotalProducts();

        long getLiveProducts();

        long getPendingReviewProducts();

        long getRejectedProducts();

        long getInactiveProducts();

        long getOutOfStockProducts();

        long getLowStockProducts();
    }

    Optional<Product> findBySkuIgnoreCase(String sku);

    boolean existsBySkuIgnoreCase(String sku);

    boolean existsBySkuIgnoreCaseAndIdNot(String sku, Long id);

    Optional<Product> findByIdAndSellerId(Long id, Long sellerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Product p WHERE p.id = :id AND p.seller.id = :sellerId")
    Optional<Product> findByIdAndSellerIdForUpdate(@Param("id") Long id, @Param("sellerId") Long sellerId);

    List<Product> findByActiveTrue();

    Page<Product> findByActiveTrue(Pageable pageable);

    Page<Product> findByActiveTrueAndCategoryIgnoreCase(String category, Pageable pageable);

    Page<Product> findByActiveTrueAndNameContainingIgnoreCase(String name, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Product p WHERE p.id = :id")
    Optional<Product> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Product p WHERE p.id IN :ids ORDER BY p.id ASC")
    List<Product> findAllByIdInForUpdate(@Param("ids") Collection<Long> ids);

    @Query("""
            SELECT DISTINCT p.category FROM Product p
            JOIN p.seller s
            LEFT JOIN s.user u
            WHERE p.active = true
              AND p.approvalStatus = com.ecommerce.entity.ProductApprovalStatus.APPROVED
              AND s.approvalStatus = com.ecommerce.entity.SellerApprovalStatus.APPROVED
              AND s.active = true
              AND (u IS NULL OR u.active = true)
            ORDER BY p.category ASC
            """)
    List<String> findDistinctActiveCategories();

    @Query("SELECT DISTINCT p.category FROM Product p ORDER BY p.category ASC")
    List<String> findAllDistinctCategories();

    @Query("SELECT DISTINCT p.category FROM Product p WHERE p.seller.id = :sellerId ORDER BY p.category ASC")
    List<String> findDistinctCategoriesBySellerId(@Param("sellerId") Long sellerId);

    long countByActiveTrue();

    long countByApprovalStatus(ProductApprovalStatus approvalStatus);

    List<Product> findByIdInAndActiveTrue(Collection<Long> ids);

    @EntityGraph(attributePaths = {"seller", "seller.user"})
    Optional<Product> findWithSellerById(Long id);

    @Query("""
            SELECT p FROM Product p
            JOIN FETCH p.seller s
            LEFT JOIN FETCH s.user u
            WHERE p.id IN :ids
              AND p.active = true
              AND p.approvalStatus = com.ecommerce.entity.ProductApprovalStatus.APPROVED
              AND s.approvalStatus = com.ecommerce.entity.SellerApprovalStatus.APPROVED
              AND s.active = true
              AND (u IS NULL OR u.active = true)
            """)
    List<Product> findStorefrontVisibleByIdIn(@Param("ids") Collection<Long> ids);

    @Query("""
            SELECT
                COUNT(p) AS totalProducts,
                COUNT(CASE WHEN p.active = true AND p.approvalStatus = com.ecommerce.entity.ProductApprovalStatus.APPROVED THEN 1 END) AS liveProducts,
                COUNT(CASE WHEN p.approvalStatus = com.ecommerce.entity.ProductApprovalStatus.PENDING_REVIEW THEN 1 END) AS pendingReviewProducts,
                COUNT(CASE WHEN p.approvalStatus = com.ecommerce.entity.ProductApprovalStatus.REJECTED THEN 1 END) AS rejectedProducts,
                COUNT(CASE WHEN p.active = false THEN 1 END) AS inactiveProducts,
                COUNT(CASE WHEN p.stockQuantity <= 0 THEN 1 END) AS outOfStockProducts,
                COUNT(CASE WHEN p.stockQuantity > 0 AND p.stockQuantity <= 5 THEN 1 END) AS lowStockProducts
            FROM Product p
            WHERE p.seller.id = :sellerId
            """)
    SellerProductStatsProjection aggregateStatsBySellerId(@Param("sellerId") Long sellerId);
}
