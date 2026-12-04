package com.ecommerce.repository;

import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for {@link Order} entities.
 */
public interface OrderRepository extends JpaRepository<Order, Long> {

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
}
