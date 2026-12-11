package com.ecommerce.repository;

import com.ecommerce.entity.Refund;
import com.ecommerce.entity.RefundStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefundRepository extends JpaRepository<Refund, Long> {
    Optional<Refund> findByReturnRequestId(Long returnRequestId);
    long countByReturnRequestSellerOrderIdAndStatusIn(Long sellerOrderId, java.util.Collection<RefundStatus> statuses);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Refund f where f.id = :id")
    Optional<Refund> findByIdForUpdate(@Param("id") Long id);
}
