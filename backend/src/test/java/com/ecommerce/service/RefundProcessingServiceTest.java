package com.ecommerce.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Refund;
import com.ecommerce.entity.RefundMethod;
import com.ecommerce.entity.RefundStatus;
import com.ecommerce.entity.ReturnReason;
import com.ecommerce.entity.ReturnRequest;
import com.ecommerce.entity.ReturnStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.entity.User;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.RefundRepository;
import com.ecommerce.repository.ReturnRequestEventRepository;
import com.ecommerce.repository.ReturnRequestRepository;
import com.ecommerce.repository.UserRepository;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RefundProcessingServiceTest {
    @Mock RefundRepository refunds;
    @Mock ReturnRequestRepository returns;
    @Mock ReturnRequestEventRepository events;
    @Mock PaymentRepository payments;
    @Mock UserRepository users;
    @Mock RazorpayGateway gateway;
    @Mock SellerFinancialService financial;

    private final AtomicReference<Refund> persistedRefund = new AtomicReference<>();
    private RefundProcessingService service;
    private RefundPersistenceService persistence;
    private ReturnRequest request;
    private SellerOrder shipment;
    private Order order;
    private User admin;
    private Payment payment;

    @BeforeEach
    void setUp() {
        persistence = new RefundPersistenceService(refunds, returns, events, payments, users, financial);
        service = new RefundProcessingService(persistence, gateway);
        shipment = org.mockito.Mockito.mock(SellerOrder.class);
        order = new Order();
        order.setId(50L);
        order.setPaymentMethod(PaymentMethod.RAZORPAY);
        order.setPaymentStatus(PaymentStatus.PAID);
        admin = new User();
        admin.setId(7L);
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        User customer = new User();
        request = new ReturnRequest(shipment, customer, ReturnReason.DAMAGED, "Item arrived damaged");
        org.springframework.test.util.ReflectionTestUtils.setField(request, "id", 31L);
        request.decide(admin, true, "Approved", java.time.Instant.now());
        request.receive(java.time.Instant.now());
        request.inspect("Damage confirmed", java.time.Instant.now());
        payment = new Payment();
        payment.setRazorpayPaymentId("pay_test_123");

        when(users.findById(7L)).thenReturn(Optional.of(admin));
        when(returns.findByIdForUpdate(31L)).thenReturn(Optional.of(request));
        when(shipment.getParentOrder()).thenReturn(order);
        when(shipment.getSubtotalAmount()).thenReturn(new BigDecimal("100.00"));
        org.mockito.Mockito.lenient().when(shipment.getStatus()).thenReturn(OrderStatus.DELIVERED);
        org.mockito.Mockito.lenient().when(payments.findTopByOrderIdOrderByCreatedAtDesc(50L))
                .thenReturn(Optional.of(payment));
        when(refunds.findByReturnRequestId(31L)).thenAnswer(invocation -> Optional.ofNullable(persistedRefund.get()));
        org.mockito.Mockito.doAnswer(invocation -> {
            Refund saved = invocation.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(saved, "id", 99L);
            persistedRefund.set(saved);
            return saved;
        }).when(refunds).saveAndFlush(any(Refund.class));
        when(refunds.save(any(Refund.class))).thenAnswer(invocation -> invocation.getArgument(0));
        org.mockito.Mockito.lenient().when(refunds.findById(anyLong()))
                .thenAnswer(invocation -> Optional.ofNullable(persistedRefund.get()));
        when(refunds.findByIdForUpdate(anyLong())).thenAnswer(invocation -> Optional.ofNullable(persistedRefund.get()));
    }

    @Test
    void processedRazorpayRefundUsesPaiseAndPostsSellerLedgerAdjustmentOnce() {
        order.setPaymentMethod(PaymentMethod.RAZORPAY);
        order.setPaymentStatus(PaymentStatus.PAID);
        when(gateway.createRefund("pay_test_123", 2550L, "shopsphere-return:31"))
                .thenReturn(new RazorpayGateway.RefundResult("rfnd_test_1", "processed"));

        var response = service.initiate(31L, new BigDecimal("25.50"), 7L);

        assertEquals(RefundStatus.PROCESSED, response.status());
        assertEquals(RefundMethod.RAZORPAY, response.method());
        assertEquals("rfnd_test_1", response.providerRefundId());
        verify(financial).recordRefundAdjustment(persistedRefund.get(), 7L);

        assertThrows(IllegalStateException.class,
                () -> service.initiate(31L, new BigDecimal("25.50"), 7L));
        verify(gateway, org.mockito.Mockito.times(1))
                .createRefund("pay_test_123", 2550L, "shopsphere-return:31");
    }

    @Test
    void uncertainRazorpayOutcomeRequiresReconciliationAndIsNeverSubmittedAgain() {
        order.setPaymentMethod(PaymentMethod.RAZORPAY);
        order.setPaymentStatus(PaymentStatus.PAID);
        when(gateway.createRefund("pay_test_123", 5000L, "shopsphere-return:31"))
                .thenThrow(new IllegalStateException("gateway timeout"));

        var response = service.initiate(31L, new BigDecimal("50.00"), 7L);

        assertEquals(RefundStatus.UNKNOWN, response.status());
        assertEquals("gateway timeout", response.failureReason());
        assertThrows(IllegalStateException.class,
                () -> service.initiate(31L, new BigDecimal("50.00"), 7L));
        verify(gateway, org.mockito.Mockito.times(1))
                .createRefund("pay_test_123", 5000L, "shopsphere-return:31");
        verify(financial, never()).recordRefundAdjustment(any(), anyLong());
    }

    @Test
    void codRefundRequiresEvidenceAndOnlyThenPostsLedgerAdjustment() {
        order.setPaymentMethod(PaymentMethod.COD);

        var pending = service.initiate(31L, new BigDecimal("40.00"), 7L);
        assertEquals(RefundMethod.COD_MANUAL, pending.method());
        assertEquals(RefundStatus.PENDING, pending.status());

        assertThrows(IllegalArgumentException.class,
                () -> service.confirmCod(pending.id(), " ", 7L));
        verify(financial, never()).recordRefundAdjustment(any(), anyLong());

        var confirmed = service.confirmCod(pending.id(), "bank-transfer-proof-41", 7L);

        assertEquals(RefundStatus.PROCESSED, confirmed.status());
        assertEquals("bank-transfer-proof-41", confirmed.evidenceReference());
        verify(financial).recordRefundAdjustment(persistedRefund.get(), 7L);
        verify(gateway, never()).createRefund(any(), anyLong(), any());
    }

    @Test
    void reconciliationSettlesARefundWithoutReissuingIt() {
        order.setPaymentMethod(PaymentMethod.RAZORPAY);
        order.setPaymentStatus(PaymentStatus.PAID);
        when(gateway.createRefund("pay_test_123", 5000L, "shopsphere-return:31"))
                .thenThrow(new IllegalStateException("gateway timeout"));
        when(gateway.findRefundByIdempotencyKey("pay_test_123", "shopsphere-return:31"))
                .thenReturn(new RazorpayGateway.RefundResult("rfnd_test_2", "processed"));

        service.initiate(31L, new BigDecimal("50.00"), 7L);
        var reconciled = service.reconcile(persistedRefund.get().getId(), 7L);

        assertEquals(RefundStatus.PROCESSED, reconciled.status());
        assertEquals("rfnd_test_2", reconciled.providerRefundId());
        verify(gateway).findRefundByIdempotencyKey("pay_test_123", "shopsphere-return:31");
        verify(gateway, org.mockito.Mockito.times(1))
                .createRefund("pay_test_123", 5000L, "shopsphere-return:31");
        verify(financial).recordRefundAdjustment(persistedRefund.get(), 7L);
        verify(returns, never()).findById(anyLong());
    }
}
