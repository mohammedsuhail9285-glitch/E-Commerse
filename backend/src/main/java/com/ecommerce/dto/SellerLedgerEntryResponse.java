package com.ecommerce.dto;

import com.ecommerce.entity.SellerEarningsEntryType;
import java.math.BigDecimal;
import java.time.Instant;

public record SellerLedgerEntryResponse(Long id, SellerEarningsEntryType type, BigDecimal amount,
        String currency, String sourceEvent, String description, String sellerOrderNumber,
        BigDecimal commissionRate, BigDecimal commissionAmount, String payoutReference,
        String actorName, Instant createdAt) {}
