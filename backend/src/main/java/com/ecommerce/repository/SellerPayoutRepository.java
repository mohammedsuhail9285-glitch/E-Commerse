package com.ecommerce.repository;

import com.ecommerce.entity.SellerPayout;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SellerPayoutRepository extends JpaRepository<SellerPayout, Long>, JpaSpecificationExecutor<SellerPayout> {
    Optional<SellerPayout> findByRequestReference(String requestReference);

    @EntityGraph(attributePaths = {"seller", "createdBy", "reviewedBy", "paymentRecordedBy"})
    Page<SellerPayout> findBySellerId(Long sellerId, Pageable pageable);

    @EntityGraph(attributePaths = {"seller", "createdBy", "reviewedBy", "paymentRecordedBy"})
    Optional<SellerPayout> findByIdAndSellerId(Long id, Long sellerId);

    long countByStatus(com.ecommerce.entity.SellerPayoutStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from SellerPayout p where p.id = :id")
    Optional<SellerPayout> findByIdForUpdate(@Param("id") Long id);
}
