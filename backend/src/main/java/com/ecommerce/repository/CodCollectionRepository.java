package com.ecommerce.repository;

import com.ecommerce.entity.CodCollection;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CodCollectionRepository extends JpaRepository<CodCollection, Long> {

    boolean existsBySellerOrderId(Long sellerOrderId);

    @EntityGraph(attributePaths = {"collectedBy", "sellerOrder"})
    Optional<CodCollection> findBySellerOrderId(Long sellerOrderId);

    @Query("SELECT COALESCE(SUM(c.amount), 0) FROM CodCollection c")
    BigDecimal sumCollectedAmount();

    @Query("SELECT COALESCE(SUM(c.amount), 0) FROM CodCollection c WHERE c.sellerOrder.seller.id = :sellerId")
    BigDecimal sumCollectedAmountBySellerId(@Param("sellerId") Long sellerId);
}
