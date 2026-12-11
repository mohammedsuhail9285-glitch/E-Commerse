package com.ecommerce.dto;

import java.math.BigDecimal;

public record SellerFinanceSummaryResponse(BigDecimal totalCollectedEarnings,
        BigDecimal pendingEarnings, BigDecimal heldEarnings, BigDecimal availableBalance,
        BigDecimal reservedPayoutAmount, BigDecimal totalPaidAmount,
        BigDecimal commissionRate, String currency) {}
