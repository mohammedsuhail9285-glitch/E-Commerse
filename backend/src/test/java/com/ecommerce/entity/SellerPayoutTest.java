package com.ecommerce.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class SellerPayoutTest {
    @Test
    void payoutLifecycleRejectsInvalidTransitionsAndRecordsManualPayment() {
        Seller seller = new Seller();
        User admin = new User();
        SellerPayout payout = new SellerPayout(seller, new BigDecimal("25.00"), "req-1", admin, Instant.now());
        assertThrows(IllegalStateException.class, () -> payout.markPaid(admin, "bank-ref", Instant.now()));
        payout.approve(admin, Instant.now());
        assertEquals(SellerPayoutStatus.APPROVED, payout.getStatus());
        payout.markPaid(admin, "bank-ref", Instant.now());
        assertEquals(SellerPayoutStatus.PAID, payout.getStatus());
        assertEquals("bank-ref", payout.getBankTransferReference());
        assertThrows(IllegalStateException.class, () -> payout.markPaid(admin, "duplicate", Instant.now()));
    }

    @Test
    void rejectionNeedsReasonAndCanOnlyFollowCreated() {
        SellerPayout payout = new SellerPayout(new Seller(), new BigDecimal("1.00"), "req-2", new User(), Instant.now());
        assertThrows(IllegalArgumentException.class, () -> payout.reject(new User(), " ", Instant.now()));
        payout.reject(new User(), "manual review", Instant.now());
        assertEquals(SellerPayoutStatus.REJECTED, payout.getStatus());
        assertThrows(IllegalStateException.class, () -> payout.approve(new User(), Instant.now()));
    }

    @Test
    void sellerOrderCommissionSnapshotIsIndependentFromLaterSellerRateChanges() {
        Seller seller = new Seller();
        seller.setCommissionRate(new BigDecimal("12.50"));
        SellerOrder order = new SellerOrder();
        order.setSeller(seller);
        order.setCommissionRate(seller.getCommissionRate());
        order.setCommissionAmount(new BigDecimal("12.50"));
        order.setNetSellerAmount(new BigDecimal("87.50"));

        seller.setCommissionRate(new BigDecimal("20.00"));
        assertEquals(new BigDecimal("12.50"), order.getCommissionRate());
        assertEquals(new BigDecimal("12.50"), order.getCommissionAmount());
        assertEquals(new BigDecimal("87.50"), order.getNetSellerAmount());
    }
}
