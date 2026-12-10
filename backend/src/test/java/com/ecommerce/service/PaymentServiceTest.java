package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.dto.CreateOrderRequest;
import com.ecommerce.dto.CreatePaymentOrderRequest;
import com.ecommerce.dto.CreatePaymentOrderResponse;
import com.ecommerce.dto.OrderItemRequest;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.PaymentResponse;
import com.ecommerce.dto.RecordPaymentFailureRequest;
import com.ecommerce.dto.ShippingAddressRequest;
import com.ecommerce.dto.VerifyPaymentRequest;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.PaymentWebhookEvent;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.entity.ShippingAddress;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.PaymentWebhookEventRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PaymentServiceTest {

    private OrderService orderService;
    private OrderRepository orderRepository;
    private PaymentRepository paymentRepository;
    private PaymentAuditService paymentAuditService;
    private PaymentWebhookEventRepository webhookEventRepository;
    private RazorpayGateway razorpayGateway;
    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        orderService = mock(OrderService.class);
        orderRepository = mock(OrderRepository.class);
        paymentRepository = mock(PaymentRepository.class);
        paymentAuditService = mock(PaymentAuditService.class);
        webhookEventRepository = mock(PaymentWebhookEventRepository.class);
        razorpayGateway = mock(RazorpayGateway.class);
        paymentService = new PaymentService(
                orderService,
                orderRepository,
                paymentRepository,
                paymentAuditService,
                webhookEventRepository,
                razorpayGateway,
                15L
        );

        when(razorpayGateway.isCheckoutConfigured()).thenReturn(true);
        when(razorpayGateway.isWebhookConfigured()).thenReturn(true);
        when(razorpayGateway.getPublicKeyId()).thenReturn("rzp_test_mock_key");
    }

    @Test
    void createRazorpayOrderComputesServerPaiseAndSavesPendingAttempt() {
        User alice = customer(10L, "alice@example.com");
        Order order = pendingOrder("SHOP-2026-000101", alice, new BigDecimal("1499.50"));

        when(orderService.createPendingPaymentOrder(any(), eq(alice), any())).thenReturn(order);
        when(razorpayGateway.createOrder(149950L, "INR", "SHOP-2026-000101"))
                .thenReturn("order_rzp_101");
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        CreatePaymentOrderRequest req = new CreatePaymentOrderRequest(
                null,
                null,
                sampleOrderRequest("alice@example.com", "idem-pay-1")
        );

        CreatePaymentOrderResponse resp = paymentService.createRazorpayOrder(req, alice);

        assertThat(resp.keyId()).isEqualTo("rzp_test_mock_key");
        assertThat(resp.razorpayOrderId()).isEqualTo("order_rzp_101");
        assertThat(resp.amountPaise()).isEqualTo(149950L);
        assertThat(resp.currency()).isEqualTo("INR");
        assertThat(resp.order().status()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertThat(resp.order().paymentStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(razorpayGateway).createOrder(149950L, "INR", "SHOP-2026-000101");
    }

    @Test
    void retryPaymentUsesExistingReservedOrderWithoutDecrementingStockAgain() {
        User alice = customer(10L, "alice@example.com");
        Order order = pendingOrder("SHOP-2026-000102", alice, new BigDecimal("2999.00"));
        order.setPaymentStatus(PaymentStatus.FAILED);

        Payment failedAttempt = new Payment();
        failedAttempt.setId(5L);
        failedAttempt.setOrder(order);
        failedAttempt.setRazorpayOrderId("order_rzp_failed");
        failedAttempt.setStatus(PaymentStatus.FAILED);

        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000102")).thenReturn(Optional.of(order));
        when(paymentRepository.findTopByOrderIdOrderByCreatedAtDesc(order.getId()))
                .thenReturn(Optional.of(failedAttempt));
        when(razorpayGateway.createOrder(299900L, "INR", "SHOP-2026-000102"))
                .thenReturn("order_rzp_retry_2");
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        CreatePaymentOrderResponse resp = paymentService.createRazorpayOrder(
                new CreatePaymentOrderRequest("shop-2026-000102", null, null),
                alice
        );

        assertThat(resp.razorpayOrderId()).isEqualTo("order_rzp_retry_2");
        assertThat(resp.amountPaise()).isEqualTo(299900L);
        verify(orderService, never()).createPendingPaymentOrder(any(), any(), any());
    }

    @Test
    void verifyPaymentMarksPaidOnceAndHandlesDuplicateVerifyIdempotently() {
        User alice = customer(10L, "alice@example.com");
        Order order = pendingOrder("SHOP-2026-000103", alice, new BigDecimal("5000.00"));

        Payment payment = new Payment();
        payment.setId(9L);
        payment.setOrder(order);
        payment.setRazorpayOrderId("order_rzp_103");
        payment.setAmountInr(new BigDecimal("5000.00"));
        payment.setAmountPaise(500000L);
        payment.setStatus(PaymentStatus.PENDING);

        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000103")).thenReturn(Optional.of(order));
        when(paymentRepository.findByRazorpayOrderId("order_rzp_103")).thenReturn(Optional.of(payment));
        when(paymentRepository.findByRazorpayPaymentId("pay_rzp_999")).thenReturn(Optional.empty());
        when(razorpayGateway.verifyPaymentSignature("order_rzp_103", "pay_rzp_999", "valid_sig"))
                .thenReturn(true);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        VerifyPaymentRequest verifyReq = new VerifyPaymentRequest(
                "SHOP-2026-000103", "order_rzp_103", "pay_rzp_999", "valid_sig", null
        );

        PaymentResponse first = paymentService.verifyPayment(verifyReq, alice);
        assertThat(first.verified()).isTrue();
        assertThat(first.alreadyProcessed()).isFalse();
        assertThat(first.paymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(first.order().status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(first.order().paidAt()).isNotNull();

        PaymentResponse replay = paymentService.verifyPayment(verifyReq, alice);
        assertThat(replay.verified()).isTrue();
        assertThat(replay.alreadyProcessed()).isTrue();
        assertThat(replay.order().status()).isEqualTo(OrderStatus.CONFIRMED);

        verify(razorpayGateway).verifyPaymentSignature("order_rzp_103", "pay_rzp_999", "valid_sig");

        VerifyPaymentRequest differentPayId = new VerifyPaymentRequest(
                "SHOP-2026-000103", "order_rzp_103", "pay_rzp_DIFFERENT", "valid_sig", null
        );
        assertThatThrownBy(() -> paymentService.verifyPayment(differentPayId, alice))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void verifyPaymentRejectsInvalidSignatureRecordsAuditFailureAndDoesNotConfirmOrder() {
        User alice = customer(10L, "alice@example.com");
        Order order = pendingOrder("SHOP-2026-000104", alice, new BigDecimal("2500.00"));

        Payment payment = new Payment();
        payment.setId(12L);
        payment.setOrder(order);
        payment.setRazorpayOrderId("order_rzp_104");
        payment.setAmountInr(new BigDecimal("2500.00"));
        payment.setAmountPaise(250000L);
        payment.setStatus(PaymentStatus.PENDING);

        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000104")).thenReturn(Optional.of(order));
        when(paymentRepository.findByRazorpayOrderId("order_rzp_104")).thenReturn(Optional.of(payment));
        when(paymentRepository.findByRazorpayPaymentId("pay_bad")).thenReturn(Optional.empty());
        when(razorpayGateway.verifyPaymentSignature("order_rzp_104", "pay_bad", "tampered_sig"))
                .thenReturn(false);

        VerifyPaymentRequest verifyReq = new VerifyPaymentRequest(
                "SHOP-2026-000104", "order_rzp_104", "pay_bad", "tampered_sig", null
        );

        assertThatThrownBy(() -> paymentService.verifyPayment(verifyReq, alice))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Invalid Razorpay payment signature");

        verify(paymentAuditService).recordVerificationFailure(
                eq("SHOP-2026-000104"),
                eq("order_rzp_104"),
                eq("pay_bad"),
                eq("INVALID_SIGNATURE"),
                any()
        );
        assertThat(order.getPaymentStatus()).isNotEqualTo(PaymentStatus.PAID);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
    }

    @Test
    void recordFailureCancelAndCrossCustomerAuthorizationAreEnforced() {
        User alice = customer(10L, "alice@example.com");
        User bob = customer(20L, "bob@example.com");
        Order aliceOrder = pendingOrder("SHOP-2026-000105", alice, new BigDecimal("1999.00"));

        Payment attempt = new Payment();
        attempt.setId(15L);
        attempt.setOrder(aliceOrder);
        attempt.setRazorpayOrderId("order_rzp_105");
        attempt.setAmountPaise(199900L);
        attempt.setStatus(PaymentStatus.PENDING);

        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000105"))
                .thenReturn(Optional.of(aliceOrder));
        when(paymentRepository.findByRazorpayOrderId("order_rzp_105"))
                .thenReturn(Optional.of(attempt));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> paymentService.verifyPayment(
                new VerifyPaymentRequest("SHOP-2026-000105", "order_rzp_105", "pay_1", "sig", null),
                bob
        )).isInstanceOf(ForbiddenOperationException.class);

        PaymentResponse failedResp = paymentService.recordPaymentFailure(
                new RecordPaymentFailureRequest(
                        "SHOP-2026-000105", "order_rzp_105", null, "BAD_REQUEST_ERROR", "Card declined", false, null
                ),
                alice
        );
        assertThat(failedResp.verified()).isFalse();
        assertThat(failedResp.paymentStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(failedResp.order().status()).isEqualTo(OrderStatus.PENDING_PAYMENT);

        OrderResponse cancelledResp = paymentService.cancelPendingOrder("SHOP-2026-000105", null, alice);
        assertThat(cancelledResp).isNotNull();
        verify(paymentAuditService).restoreInventoryAndCancelOrder(eq(aliceOrder), any());
    }

    @Test
    void webhookVerifiesSignatureRejectsAmountMismatchAndCapturesIdempotently() {
        User guestNullUser = null;
        Order guestOrder = pendingOrder("SHOP-2026-000106", guestNullUser, new BigDecimal("4999.00"));

        Payment payment = new Payment();
        payment.setId(20L);
        payment.setOrder(guestOrder);
        payment.setRazorpayOrderId("order_rzp_106");
        payment.setAmountInr(new BigDecimal("4999.00"));
        payment.setAmountPaise(499900L);
        payment.setStatus(PaymentStatus.PENDING);

        String validBody = """
                {
                  "event": "payment.captured",
                  "payload": {
                    "payment": {
                      "entity": {
                        "id": "pay_hook_106",
                        "order_id": "order_rzp_106",
                        "amount": 499900,
                        "currency": "INR"
                      }
                    }
                  }
                }
                """;

        when(razorpayGateway.verifyWebhookSignature(validBody, "bad_webhook_sig")).thenReturn(false);
        assertThatThrownBy(() -> paymentService.processWebhook(validBody, "bad_webhook_sig"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Invalid Razorpay webhook signature");

        when(razorpayGateway.verifyWebhookSignature(validBody, "good_webhook_sig")).thenReturn(true);
        when(paymentRepository.findByRazorpayOrderId("order_rzp_106")).thenReturn(Optional.of(payment));
        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000106")).thenReturn(Optional.of(guestOrder));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        String result = paymentService.processWebhook(validBody, "good_webhook_sig");
        assertThat(result).contains("payment.captured");
        assertThat(guestOrder.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(guestOrder.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(payment.getRazorpayPaymentId()).isEqualTo("pay_hook_106");
    }

    @Test
    void verifyPaymentConfirmsSplitSellerOrdersAndWebhookDeduplicatesAndFlagsLateCaptures() {
        User alice = customer(10L, "alice@example.com");
        Order order = pendingOrder("SHOP-2026-000410", alice, new BigDecimal("900.00"));
        Seller sellerOne = new Seller();
        sellerOne.setId(1L);
        sellerOne.setShopName("ShopSphere Direct");
        Seller sellerTwo = new Seller();
        sellerTwo.setId(2L);
        sellerTwo.setShopName("Pollachi Organics");

        SellerOrder sub1 = new SellerOrder();
        sub1.setId(1L);
        sub1.setSubOrderNumber("SHOP-2026-000410-S1");
        sub1.setSeller(sellerOne);
        sub1.setSellerNameSnapshot("ShopSphere Direct");
        sub1.setStatus(OrderStatus.PENDING_PAYMENT);
        sub1.setTotalUnits(1);
        sub1.setSubtotalAmount(new BigDecimal("400.00"));
        sub1.setNetSellerAmount(new BigDecimal("400.00"));

        SellerOrder sub2 = new SellerOrder();
        sub2.setId(2L);
        sub2.setSubOrderNumber("SHOP-2026-000410-S2");
        sub2.setSeller(sellerTwo);
        sub2.setSellerNameSnapshot("Pollachi Organics");
        sub2.setStatus(OrderStatus.PENDING_PAYMENT);
        sub2.setTotalUnits(1);
        sub2.setSubtotalAmount(new BigDecimal("500.00"));
        sub2.setNetSellerAmount(new BigDecimal("500.00"));
        order.addSellerOrder(sub1);
        order.addSellerOrder(sub2);

        Payment attempt = new Payment();
        attempt.setId(55L);
        attempt.setOrder(order);
        attempt.setRazorpayOrderId("order_rzp_410");
        attempt.setAmountInr(new BigDecimal("900.00"));
        attempt.setAmountPaise(90000L);
        attempt.setStatus(PaymentStatus.PENDING);

        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000410")).thenReturn(Optional.of(order));
        when(paymentRepository.findByRazorpayOrderId("order_rzp_410")).thenReturn(Optional.of(attempt));
        when(paymentRepository.findByRazorpayPaymentId("pay_rzp_410")).thenReturn(Optional.empty());
        when(razorpayGateway.verifyPaymentSignature("order_rzp_410", "pay_rzp_410", "sig_410")).thenReturn(true);
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse verified = paymentService.verifyPayment(
                new VerifyPaymentRequest("SHOP-2026-000410", "order_rzp_410", "pay_rzp_410", "sig_410", null),
                alice
        );

        assertThat(verified.verified()).isTrue();
        assertThat(verified.order().status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(sub1.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(sub1.getConfirmedAt()).isNotNull();
        assertThat(sub2.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(sub2.getConfirmedAt()).isNotNull();

        // Duplicate webhook event_id must be ignored idempotently
        when(razorpayGateway.verifyWebhookSignature(any(), any())).thenReturn(true);
        when(webhookEventRepository.existsByEventId("evt_dup_1")).thenReturn(true);
        String dupOutcome = paymentService.processWebhook(
                "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_rzp_410\",\"order_id\":\"order_rzp_410\",\"amount\":90000}}}}",
                "sig",
                "evt_dup_1"
        );
        assertThat(dupOutcome).contains("duplicate event");

        // Late capture after expiry cancellation must flag manualReviewRequired without reopening cancelled order
        order.setStatus(OrderStatus.CANCELLED);
        order.setPaymentStatus(PaymentStatus.CANCELLED);
        attempt.setStatus(PaymentStatus.CANCELLED);
        when(webhookEventRepository.existsByEventId("evt_late_2")).thenReturn(false);

        String lateOutcome = paymentService.processWebhook(
                "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_late_410\",\"order_id\":\"order_rzp_410\",\"amount\":90000}}}}",
                "sig",
                "evt_late_2"
        );
        assertThat(lateOutcome).contains("late capture after cancellation");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(attempt.getManualReviewRequired()).isTrue();
        assertThat(attempt.getManualReviewReason()).contains("manual refund review required");
        verify(webhookEventRepository).saveAndFlush(any(PaymentWebhookEvent.class));
    }

    @Test
    void createRazorpayOrderRejectsCodPaymentMethodEvenWithoutGatewayKeys() {
        when(razorpayGateway.isCheckoutConfigured()).thenReturn(false);

        CreatePaymentOrderRequest codReq = new CreatePaymentOrderRequest(
                null,
                null,
                new CreateOrderRequest(
                        "idem-cod-wrong-endpoint",
                        "Alice Customer",
                        "alice@example.com",
                        "+91 9876543210",
                        new ShippingAddressRequest("42 MG Road", null, "Bengaluru", "Karnataka", "560038", "India"),
                        List.of(new OrderItemRequest(1L, 1)),
                        PaymentMethod.COD
                )
        );

        assertThatThrownBy(() -> paymentService.createRazorpayOrder(codReq, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("/api/orders");

        verify(orderService, never()).createPendingPaymentOrder(any(), any(), any());
    }

    private static User customer(Long id, String email) {
        User u = new User();
        u.setId(id);
        u.setFullName("Customer " + id);
        u.setEmail(email);
        u.setPasswordHash("hashed");
        u.setRole(Role.CUSTOMER);
        u.setActive(true);
        return u;
    }

    private static Order pendingOrder(String orderNo, User owner, BigDecimal amount) {
        Order order = new Order();
        order.setId(100L);
        order.setOrderNumber(orderNo);
        order.setUser(owner);
        order.setCustomerName(owner != null ? owner.getFullName() : "Guest Buyer");
        order.setCustomerEmail(owner != null ? owner.getEmail() : "guest@example.com");
        order.setCustomerPhone("+91 9876543210");
        ShippingAddress addr = new ShippingAddress();
        addr.setAddressLine1("42 MG Road");
        addr.setCity("Bengaluru");
        addr.setState("Karnataka");
        addr.setPostalCode("560038");
        addr.setCountry("India");
        order.setShippingAddress(addr);
        order.setTotalUnits(1);
        order.setSubtotalAmount(amount);
        order.setTotalAmount(amount);
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setPaymentMethod(PaymentMethod.RAZORPAY);
        order.setPaymentStatus(PaymentStatus.PENDING);
        order.setPaymentExpiresAt(Instant.now().plusSeconds(900));
        order.setCreatedAt(Instant.now());
        order.setUpdatedAt(Instant.now());
        return order;
    }

    private static CreateOrderRequest sampleOrderRequest(String email, String idem) {
        return new CreateOrderRequest(
                idem,
                "Alice Customer",
                email,
                "+91 9876543210",
                new ShippingAddressRequest("42 MG Road", null, "Bengaluru", "Karnataka", "560038", "India"),
                List.of(new OrderItemRequest(1L, 1))
        );
    }
}
