package com.ecommerce.repository;

import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for {@link Order} entities.
 */
public interface OrderRepository extends JpaRepository<Order, Long>, JpaSpecificationExecutor<Order> {

    /**
     * Projection for aggregate status counts computed directly in PostgreSQL.
     */
    interface OrderStatusCountProjection {
        OrderStatus getStatus();

        long getTotal();
    }

    /**
     * Projection for aggregate payment method counts computed directly in PostgreSQL.
     */
    interface PaymentMethodCountProjection {
        PaymentMethod getPaymentMethod();

        long getTotal();
    }

    @EntityGraph(attributePaths = {"items", "user"})
    Optional<Order> findByOrderNumberIgnoreCaseAndCustomerEmailIgnoreCase(
            String orderNumber,
            String customerEmail
    );

    @EntityGraph(attributePaths = {"items", "user"})
    Optional<Order> findByOrderNumberIgnoreCase(String orderNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE UPPER(o.orderNumber) = UPPER(:orderNumber)")
    Optional<Order> findByOrderNumberForUpdate(@Param("orderNumber") String orderNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.status = :status AND o.paymentExpiresAt IS NOT NULL AND o.paymentExpiresAt < :cutoff")
    List<Order> findExpiredPendingOrdersForUpdate(@Param("status") OrderStatus status, @Param("cutoff") Instant cutoff);

    @EntityGraph(attributePaths = {"items", "user"})
    Optional<Order> findByIdempotencyKey(String idempotencyKey);

    List<Order> findByUserIdOrderByCreatedAtDesc(Long userId);

    @Query("SELECT o.status AS status, COUNT(o) AS total FROM Order o GROUP BY o.status")
    List<OrderStatusCountProjection> countOrdersGroupedByStatus();

    @Query("SELECT o.paymentMethod AS paymentMethod, COUNT(o) AS total FROM Order o GROUP BY o.paymentMethod")
    List<PaymentMethodCountProjection> countOrdersGroupedByPaymentMethod();

    long countByPaymentStatus(PaymentStatus paymentStatus);

    @Query("SELECT COALESCE(SUM(o.totalAmount), 0) FROM Order o "
            + "WHERE o.paymentMethod = com.ecommerce.entity.PaymentMethod.RAZORPAY "
            + "AND o.paymentStatus = com.ecommerce.entity.PaymentStatus.PAID "
            + "AND o.status <> com.ecommerce.entity.OrderStatus.CANCELLED")
    BigDecimal sumPaidOrderRevenue();

    @Query("SELECT COUNT(oi) FROM OrderItem oi WHERE oi.product.id = :productId")
    long countOrderItemReferences(@Param("productId") Long productId);
}
