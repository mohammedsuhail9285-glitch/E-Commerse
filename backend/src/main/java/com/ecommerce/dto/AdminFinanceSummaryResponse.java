package com.ecommerce.dto;

import java.math.BigDecimal;

public record AdminFinanceSummaryResponse(BigDecimal availableLiabilities,
        BigDecimal reservedPayouts, BigDecimal paidPayouts, long createdPayoutCount,
        long approvedPayoutCount, long rejectedPayoutCount, long paidPayoutCount,
        long heldPaymentReviewCount, String currency) {}
