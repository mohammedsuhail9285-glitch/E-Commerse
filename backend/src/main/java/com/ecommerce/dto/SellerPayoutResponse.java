package com.ecommerce.dto;

import com.ecommerce.entity.SellerPayoutStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record SellerPayoutResponse(Long id, Long sellerId, String sellerName, BigDecimal amount,
        String currency, SellerPayoutStatus status, String requestReference, Instant createdAt,
        String createdBy, Instant reviewedAt, String reviewedBy, String rejectionReason,
        Instant paidAt, String transactionReference, String paymentRecordedBy) {}
