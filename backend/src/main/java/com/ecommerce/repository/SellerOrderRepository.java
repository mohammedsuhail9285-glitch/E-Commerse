package com.ecommerce.repository;

import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.SellerOrder;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for seller-owned {@link SellerOrder} shipments.
 */
public interface SellerOrderRepository extends JpaRepository<SellerOrder, Long>, JpaSpecificationExecutor<SellerOrder> {

    List<SellerOrder> findBySellerIdOrderByIdAsc(Long sellerId);

    @EntityGraph(attributePaths = {"parentOrder", "items", "items.product", "seller"})
    List<SellerOrder> findByParentOrderUserIdAndStatus(Long userId, OrderStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select so from SellerOrder so where so.id = :id")
    Optional<SellerOrder> findByIdForReturnUpdate(@Param("id") Long id);

    interface SellerOrderStatusCountProjection {
        OrderStatus getStatus();

        long getTotal();
    }

    @EntityGraph(attributePaths = {"parentOrder", "items", "seller"})
    Optional<SellerOrder> findBySubOrderNumberIgnoreCaseAndSellerId(String subOrderNumber, Long sellerId);

    @EntityGraph(attributePaths = {"parentOrder", "items", "seller"})
    Optional<SellerOrder> findBySubOrderNumberIgnoreCaseAndParentOrderId(String subOrderNumber, Long parentOrderId);

    @EntityGraph(attributePaths = {"items", "seller"})
    List<SellerOrder> findByParentOrderIdOrderByIdAsc(Long parentOrderId);

    @Query("""
            SELECT so.status AS status, COUNT(so) AS total
            FROM SellerOrder so
            JOIN so.parentOrder po
            WHERE so.seller.id = :sellerId
              AND so.status <> com.ecommerce.entity.OrderStatus.PENDING_PAYMENT
              AND NOT (
                  so.status = com.ecommerce.entity.OrderStatus.CANCELLED
                  AND po.paymentMethod = com.ecommerce.entity.PaymentMethod.RAZORPAY
                  AND so.confirmedAt IS NULL
              )
            GROUP BY so.status
            """)
    List<SellerOrderStatusCountProjection> countOperationalOrdersByStatus(@Param("sellerId") Long sellerId);

    @Query("""
            SELECT COALESCE(SUM(so.subtotalAmount), 0)
            FROM SellerOrder so
            JOIN so.parentOrder po
            WHERE so.seller.id = :sellerId
              AND so.status <> com.ecommerce.entity.OrderStatus.CANCELLED
              AND (
                  (po.paymentMethod = com.ecommerce.entity.PaymentMethod.RAZORPAY
                   AND po.paymentStatus = :paidStatus)
                  OR EXISTS (
                      SELECT cc.id FROM CodCollection cc WHERE cc.sellerOrder = so
                  )
              )
            """)
    BigDecimal sumPaidGrossRevenueBySellerId(
            @Param("sellerId") Long sellerId,
            @Param("paidStatus") PaymentStatus paidStatus
    );

    @Query("""
            SELECT COALESCE(SUM(so.netSellerAmount), 0)
            FROM SellerOrder so
            JOIN so.parentOrder po
            WHERE so.seller.id = :sellerId
              AND so.status <> com.ecommerce.entity.OrderStatus.CANCELLED
              AND (
                  (po.paymentMethod = com.ecommerce.entity.PaymentMethod.RAZORPAY
                   AND po.paymentStatus = :paidStatus)
                  OR EXISTS (
                      SELECT cc.id FROM CodCollection cc WHERE cc.sellerOrder = so
                  )
              )
            """)
    BigDecimal sumPaidNetEarningsBySellerId(
            @Param("sellerId") Long sellerId,
            @Param("paidStatus") PaymentStatus paidStatus
    );
}
