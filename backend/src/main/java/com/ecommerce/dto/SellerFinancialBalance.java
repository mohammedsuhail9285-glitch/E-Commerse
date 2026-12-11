package com.ecommerce.dto;

import java.math.BigDecimal;

/** Mutually exclusive INR buckets; pending/held are not posted to the available ledger. */
public record SellerFinancialBalance(BigDecimal pendingEarnings, BigDecimal heldEarnings,
        BigDecimal availableEarnings, BigDecimal reservedEarnings, BigDecimal paidEarnings,
        String currency) {}
