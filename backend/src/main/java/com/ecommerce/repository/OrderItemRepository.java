package com.ecommerce.repository;

import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.OrderStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    @EntityGraph(attributePaths = {"order", "product", "product.seller", "sellerOrder", "seller"})
    @Query("""
            SELECT item FROM OrderItem item
            JOIN item.sellerOrder shipment
            WHERE item.id = :orderItemId
              AND item.order.user.id = :customerId
              AND shipment.status = :delivered
              AND shipment.deliveredAt IS NOT NULL
            """)
    Optional<OrderItem> findDeliveredPurchase(
            @Param("orderItemId") Long orderItemId,
            @Param("customerId") Long customerId,
            @Param("delivered") OrderStatus delivered
    );

    @EntityGraph(attributePaths = {"order", "product", "product.seller", "sellerOrder", "seller"})
    @Query("""
            SELECT item FROM OrderItem item
            JOIN item.sellerOrder shipment
            WHERE item.order.user.id = :customerId
              AND shipment.status = :delivered
              AND shipment.deliveredAt IS NOT NULL
              AND NOT EXISTS (
                  SELECT review.id FROM ProductReview review WHERE review.orderItem.id = item.id
              )
            ORDER BY shipment.deliveredAt DESC, item.id DESC
            """)
    List<OrderItem> findReviewEligiblePurchases(
            @Param("customerId") Long customerId,
            @Param("delivered") OrderStatus delivered
    );
}
