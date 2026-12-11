package com.ecommerce.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.argThat;

import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.Role;
import com.ecommerce.dto.CreateSellerPayoutRequest;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Refund;
import com.ecommerce.entity.RefundMethod;
import com.ecommerce.entity.ReturnReason;
import com.ecommerce.entity.ReturnRequest;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerEarningsLedgerEntry;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.entity.SellerPayout;
import com.ecommerce.entity.SellerPayoutStatus;
import com.ecommerce.entity.User;
import com.ecommerce.repository.CodCollectionRepository;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.PaymentReviewResolutionRepository;
import com.ecommerce.repository.SellerEarningsLedgerRepository;
import com.ecommerce.repository.SellerOrderRepository;
import com.ecommerce.repository.SellerPayoutRepository;
import com.ecommerce.repository.SellerPayoutRepository;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.repository.UserRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

@ExtendWith(MockitoExtension.class)
class SellerFinancialServiceTest {
    @Mock SellerRepository sellers;
    @Mock SellerOrderRepository sellerOrders;
    @Mock SellerEarningsLedgerRepository ledger;
    @Mock SellerPayoutRepository payouts;
    @Mock CodCollectionRepository codCollections;
    @Mock PaymentRepository payments;
    @Mock UserRepository users;
    @Mock PaymentReviewResolutionRepository reviewResolutions;
    private SellerFinancialService service;
    private SellerOrder shipment;
    private Order parent;

    @BeforeEach
    void setUp() {
        service = new SellerFinancialService(sellers, sellerOrders, ledger, payouts, codCollections, payments, users, reviewResolutions);
        parent = new Order();
        parent.setId(10L);
        parent.setPaymentMethod(PaymentMethod.RAZORPAY);
        parent.setPaymentStatus(PaymentStatus.PAID);
        shipment = new SellerOrder();
        shipment.setId(20L);
        Seller seller = new Seller();
        seller.setId(5L);
        shipment.setSeller(seller);
        shipment.setParentOrder(parent);
        shipment.setStatus(OrderStatus.DELIVERED);
        shipment.setNetSellerAmount(new BigDecimal("123.45"));
    }

    @Test
    void razorpayCreditRequiresPaidParentAndDeliveryAndNoReviewHold() {
        when(sellers.findByIdForFinancialUpdate(5L)).thenReturn(Optional.of(shipment.getSeller()));
        when(sellerOrders.findById(20L)).thenReturn(Optional.of(shipment));
        when(ledger.findByIdempotencyKey("seller-order:20:earning:v1")).thenReturn(Optional.empty());
        when(payments.existsByOrderIdAndManualReviewRequiredTrue(10L)).thenReturn(false);
        assertTrue(service.postEligibleEarning(20L, null));
        verify(ledger).save(any(SellerEarningsLedgerEntry.class));

        parent.setPaymentStatus(PaymentStatus.PENDING);
        assertFalse(service.postEligibleEarning(20L, null));
        shipment.setStatus(OrderStatus.SHIPPED);
        assertFalse(service.postEligibleEarning(20L, null));
    }

    @Test
    void codRequiresShipmentCollectionAndDeliveredStatus() {
        when(sellers.findByIdForFinancialUpdate(5L)).thenReturn(Optional.of(shipment.getSeller()));
        parent.setPaymentMethod(PaymentMethod.COD);
        shipment.setStatus(OrderStatus.DELIVERED);
        when(sellerOrders.findById(20L)).thenReturn(Optional.of(shipment));
        when(codCollections.existsBySellerOrderId(20L)).thenReturn(false);
        assertFalse(service.postEligibleEarning(20L, null));
        verify(ledger, never()).save(any());
        when(codCollections.existsBySellerOrderId(20L)).thenReturn(true);
        when(ledger.findByIdempotencyKey("seller-order:20:earning:v1")).thenReturn(Optional.empty());
        assertTrue(service.postEligibleEarning(20L, null));
    }

    @Test
    void cancelledAndManualReviewOrdersRemainIneligible() {
        when(sellers.findByIdForFinancialUpdate(5L)).thenReturn(Optional.of(shipment.getSeller()));
        when(sellerOrders.findById(20L)).thenReturn(Optional.of(shipment));
        shipment.setStatus(OrderStatus.CANCELLED);
        assertFalse(service.postEligibleEarning(20L, null));
        shipment.setStatus(OrderStatus.DELIVERED);
        when(payments.existsByOrderIdAndManualReviewRequiredTrue(10L)).thenReturn(true);
        assertFalse(service.postEligibleEarning(20L, null));
        verify(ledger, never()).save(any());
    }

    @Test
    void duplicateLedgerEventIsIdempotent() {
        when(sellers.findByIdForFinancialUpdate(5L)).thenReturn(Optional.of(shipment.getSeller()));
        when(sellerOrders.findById(20L)).thenReturn(Optional.of(shipment));
        when(payments.existsByOrderIdAndManualReviewRequiredTrue(10L)).thenReturn(false);
        when(ledger.findByIdempotencyKey("seller-order:20:earning:v1")).thenReturn(Optional.of(new SellerEarningsLedgerEntry(
                shipment.getSeller(), shipment, null, com.ecommerce.entity.SellerEarningsEntryType.EARNING_CREDIT,
                new BigDecimal("123.45"), "SELLER_ORDER_DELIVERED", "seller-order:20:earning:v1", null, null)));
        assertFalse(service.postEligibleEarning(20L, null));
        verify(ledger, never()).save(any());
    }

    @Test
    void payoutApprovalRejectsAmountAboveAvailableAndUsesSellerLock() {
        User admin = new User();
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        Seller seller = new Seller();
        seller.setId(3L);
        SellerPayout payout = new SellerPayout(seller, new BigDecimal("25.00"), "req-25", admin,
                java.time.Instant.now());
        when(users.findById(7L)).thenReturn(Optional.of(admin));
        when(payouts.findByIdForUpdate(8L)).thenReturn(Optional.of(payout));
        when(sellers.findByIdForFinancialUpdate(3L)).thenReturn(Optional.of(seller));
        when(ledger.sumSignedBalance(3L)).thenReturn(new BigDecimal("24.99"));

        assertThrows(IllegalArgumentException.class, () -> service.approvePayout(8L, 7L));
        assertEquals(SellerPayoutStatus.CREATED, payout.getStatus());
        verify(ledger, never()).save(any());
        verify(sellers).findByIdForFinancialUpdate(3L);
    }

    @Test
    void payoutRequestRejectsNonPositiveAmount() {
        User admin = new User();
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        when(users.findById(7L)).thenReturn(Optional.of(admin));
        when(sellers.findByIdForFinancialUpdate(3L)).thenReturn(Optional.of(new Seller()));
        assertThrows(IllegalArgumentException.class, () -> service.createPayout(3L,
                new CreateSellerPayoutRequest(3L, BigDecimal.ZERO, "request-zero"), 7L));
        verify(payouts, never()).save(any());
    }

    @Test
    void sellerBalanceLookupResolvesOnlyAuthenticatedUsersSeller() {
        Seller seller = new Seller();
        seller.setId(3L);
        when(sellers.findByUserId(17L)).thenReturn(Optional.of(seller));
        when(sellers.findByIdForFinancialUpdate(3L)).thenReturn(Optional.of(seller));
        when(sellerOrders.findBySellerIdOrderByIdAsc(3L)).thenReturn(java.util.List.of());
        when(ledger.findBySellerIdOrderByCreatedAtAscIdAsc(3L)).thenReturn(java.util.List.of());
        when(ledger.sumSignedBalance(3L)).thenReturn(BigDecimal.ZERO);

        service.getBalanceForSellerUser(17L);
        verify(sellers).findByUserId(17L);
        verify(sellerOrders, org.mockito.Mockito.times(2)).findBySellerIdOrderByIdAsc(3L);
    }

    @Test
    void payoutAndSellerRepositoryQueriesDeclarePessimisticWriteLocks() throws Exception {
        assertEquals(LockModeType.PESSIMISTIC_WRITE,
                SellerPayoutRepository.class.getMethod("findByIdForUpdate", Long.class)
                        .getAnnotation(Lock.class).value());
        assertEquals(LockModeType.PESSIMISTIC_WRITE,
                SellerRepository.class.getMethod("findByIdForFinancialUpdate", Long.class)
                        .getAnnotation(Lock.class).value());
    }

    @Test
    void newlyFlaggedReviewReversesPreviouslyPostedCreditIntoHeldBalance() {
        Seller seller = new Seller();
        seller.setId(3L);
        shipment.setSeller(seller);
        when(sellers.findByIdForFinancialUpdate(3L)).thenReturn(Optional.of(seller));
        when(sellerOrders.findBySellerIdOrderByIdAsc(3L)).thenReturn(java.util.List.of(shipment));
        when(payments.existsByOrderIdAndManualReviewRequiredTrue(10L)).thenReturn(true);
        Payment reviewPayment = new Payment();
        org.springframework.test.util.ReflectionTestUtils.setField(reviewPayment, "manualReviewCycle", 1);
        when(payments.findTopByOrderIdOrderByCreatedAtDesc(10L)).thenReturn(Optional.of(reviewPayment));
        SellerEarningsLedgerEntry original = new SellerEarningsLedgerEntry(seller, shipment, null,
                com.ecommerce.entity.SellerEarningsEntryType.EARNING_CREDIT, new BigDecimal("123.45"),
                "SELLER_ORDER_DELIVERED", "seller-order:20:earning:v1", null, null);
        when(ledger.findByIdempotencyKey("seller-order:20:earning:v1")).thenReturn(Optional.of(original));
        when(ledger.findByIdempotencyKey("seller-order:20:eligibility-reversal:review:1")).thenReturn(Optional.empty());
        when(ledger.findBySellerIdOrderByCreatedAtAscIdAsc(3L)).thenReturn(java.util.List.of(original));
        when(ledger.sumSignedBalance(3L)).thenReturn(BigDecimal.ZERO);

        var balance = service.getBalance(3L);

        assertEquals(new BigDecimal("123.45"), balance.heldEarnings());
        assertEquals(BigDecimal.ZERO.setScale(2), balance.availableEarnings());
        verify(ledger).save(argThat(entry -> entry.getEntryType() ==
                com.ecommerce.entity.SellerEarningsEntryType.REVERSAL
                && entry.getAmount().compareTo(new BigDecimal("-123.45")) == 0));
    }

    @Test
    void reviewOnUndeliveredShipmentRemainsPendingRatherThanHeld() {
        Seller seller = new Seller();
        seller.setId(3L);
        shipment.setSeller(seller);
        shipment.setStatus(OrderStatus.SHIPPED);
        when(sellers.findByIdForFinancialUpdate(3L)).thenReturn(Optional.of(seller));
        when(sellerOrders.findBySellerIdOrderByIdAsc(3L)).thenReturn(java.util.List.of(shipment));
        when(payments.existsByOrderIdAndManualReviewRequiredTrue(10L)).thenReturn(true);
        when(ledger.findBySellerIdOrderByCreatedAtAscIdAsc(3L)).thenReturn(java.util.List.of());
        when(ledger.sumSignedBalance(3L)).thenReturn(BigDecimal.ZERO);

        var balance = service.getBalance(3L);

        assertEquals(BigDecimal.ZERO.setScale(2), balance.heldEarnings());
        assertEquals(new BigDecimal("123.45"), balance.pendingEarnings());
    }

    @Test
    void losingDeliveryEligibilityReversesPriorCreditAndReturnsAmountToPending() {
        Seller seller = new Seller();
        seller.setId(3L);
        shipment.setSeller(seller);
        shipment.setStatus(OrderStatus.SHIPPED);
        SellerEarningsLedgerEntry original = new SellerEarningsLedgerEntry(seller, shipment, null,
                com.ecommerce.entity.SellerEarningsEntryType.EARNING_CREDIT, new BigDecimal("123.45"),
                "SELLER_ORDER_DELIVERED", "seller-order:20:earning:v1", null, null);
        SellerEarningsLedgerEntry reversal = new SellerEarningsLedgerEntry(seller, shipment, null,
                com.ecommerce.entity.SellerEarningsEntryType.REVERSAL, new BigDecimal("-123.45"),
                "EARNING_BECAME_INELIGIBLE", "seller-order:20:eligibility-reversal:v1", null, null);
        when(sellers.findByIdForFinancialUpdate(3L)).thenReturn(Optional.of(seller));
        when(sellerOrders.findBySellerIdOrderByIdAsc(3L)).thenReturn(java.util.List.of(shipment));
        when(payments.existsByOrderIdAndManualReviewRequiredTrue(10L)).thenReturn(false);
        when(ledger.findByIdempotencyKey("seller-order:20:earning:v1")).thenReturn(Optional.of(original));
        when(ledger.findByIdempotencyKey("seller-order:20:eligibility-reversal:v1")).thenReturn(Optional.empty());
        when(ledger.findBySellerIdOrderByCreatedAtAscIdAsc(3L)).thenReturn(java.util.List.of(original, reversal));
        when(ledger.sumSignedBalance(3L)).thenReturn(BigDecimal.ZERO);

        var balance = service.getBalance(3L);

        assertEquals(new BigDecimal("123.45"), balance.pendingEarnings());
        verify(ledger).save(argThat(entry -> entry.getEntryType() ==
                com.ecommerce.entity.SellerEarningsEntryType.REVERSAL
                && entry.getIdempotencyKey().equals("seller-order:20:eligibility-reversal:v1")
                && entry.getAmount().compareTo(new BigDecimal("-123.45")) == 0));
    }

    @Test
    void confirmedRefundPostsOneProportionalSellerAdjustmentToThePhaseFourLedger() {
        Seller seller = shipment.getSeller();
        User admin = new User();
        admin.setId(7L);
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        when(users.findById(7L)).thenReturn(Optional.of(admin));
        when(sellers.findByIdForFinancialUpdate(5L)).thenReturn(Optional.of(seller));

        shipment.setSubtotalAmount(new BigDecimal("200.00"));
        shipment.setNetSellerAmount(new BigDecimal("123.45"));
        ReturnRequest request = new ReturnRequest(shipment, new User(), ReturnReason.DAMAGED, "Damage");
        Refund refund = new Refund(request, new BigDecimal("50.00"), RefundMethod.RAZORPAY,
                "shopsphere-return:8", admin, java.time.Instant.now());
        org.springframework.test.util.ReflectionTestUtils.setField(refund, "id", 55L);
        String key = "refund:55:seller-ledger-adjustment";
        java.util.concurrent.atomic.AtomicReference<SellerEarningsLedgerEntry> stored =
                new java.util.concurrent.atomic.AtomicReference<>();
        when(ledger.findByIdempotencyKey(key)).thenAnswer(invocation -> Optional.ofNullable(stored.get()));
        when(ledger.save(any(SellerEarningsLedgerEntry.class))).thenAnswer(invocation -> {
            SellerEarningsLedgerEntry entry = invocation.getArgument(0);
            stored.set(entry);
            return entry;
        });

        SellerEarningsLedgerEntry entry = service.recordRefundAdjustment(refund, 7L);
        SellerEarningsLedgerEntry duplicate = service.recordRefundAdjustment(refund, 7L);

        assertEquals(new BigDecimal("-30.86"), entry.getAmount());
        assertEquals(com.ecommerce.entity.SellerEarningsEntryType.ADJUSTMENT, entry.getEntryType());
        assertEquals("CUSTOMER_REFUND_CONFIRMED", entry.getSourceEvent());
        assertEquals(refund, entry.getRefund());
        assertEquals(entry, duplicate);
        verify(ledger, org.mockito.Mockito.times(1)).save(any(SellerEarningsLedgerEntry.class));
    }
}
