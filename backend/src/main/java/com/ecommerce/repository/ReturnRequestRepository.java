package com.ecommerce.repository;

import com.ecommerce.entity.ReturnRequest;
import com.ecommerce.entity.ReturnStatus;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.EntityGraph;

public interface ReturnRequestRepository extends JpaRepository<ReturnRequest, Long> {
    Page<ReturnRequest> findByCustomerId(Long userId, Pageable pageable);
    Page<ReturnRequest> findBySellerOrderSellerId(Long sellerId, Pageable pageable);
    Page<ReturnRequest> findByStatus(ReturnStatus status, Pageable pageable);
    boolean existsBySellerOrderIdAndStatusIn(Long sellerOrderId, java.util.Collection<ReturnStatus> statuses);
    @EntityGraph(attributePaths = {"sellerOrder", "sellerOrder.seller", "sellerOrder.parentOrder", "customer", "decidedBy"})
    Page<ReturnRequest> findAllByOrderByCreatedAtDesc(Pageable pageable);
    @EntityGraph(attributePaths = {"sellerOrder", "sellerOrder.seller", "sellerOrder.parentOrder", "customer", "decidedBy"})
    Optional<ReturnRequest> findDetailedById(Long id);
    Optional<ReturnRequest> findByIdAndCustomerId(Long id, Long userId);
    Optional<ReturnRequest> findByIdAndSellerOrderSellerId(Long id, Long sellerId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReturnRequest r where r.id = :id")
    Optional<ReturnRequest> findByIdForUpdate(@Param("id") Long id);
}
