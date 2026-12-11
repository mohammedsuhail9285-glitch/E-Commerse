package com.ecommerce.service;

import com.ecommerce.dto.CreateOrderRequest;
import com.ecommerce.dto.CreatePaymentOrderRequest;
import com.ecommerce.dto.CreatePaymentOrderResponse;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.PaymentResponse;
import com.ecommerce.dto.RecordPaymentFailureRequest;
import com.ecommerce.dto.VerifyPaymentRequest;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.PaymentWebhookEvent;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.PaymentWebhookEventRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.hibernate.Hibernate;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates secure Razorpay order initialization, server-side signature verification,
 * webhook reconciliation, retry handling, and safe inventory restoration on cancellation/expiry.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final BigDecimal PAISE_MULTIPLIER = BigDecimal.valueOf(100);
    private static final String CURRENCY_INR = "INR";

    private final OrderService orderService;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentAuditService paymentAuditService;
    private final PaymentWebhookEventRepository webhookEventRepository;
    private final RazorpayGateway razorpayGateway;
    private final long reservationMinutes;
    private final NotificationService notifications;

    public PaymentService(
            OrderService orderService,
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            PaymentAuditService paymentAuditService,
            RazorpayGateway razorpayGateway,
            long reservationMinutes
    ) {
        this(
                orderService,
                orderRepository,
                paymentRepository,
                paymentAuditService,
                null,
                razorpayGateway,
                reservationMinutes,
                null
        );
    }

    public PaymentService(
            OrderService orderService,
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            PaymentAuditService paymentAuditService,
            PaymentWebhookEventRepository webhookEventRepository,
            RazorpayGateway razorpayGateway,
            @Value("${app.payments.expiration-minutes:15}") long reservationMinutes
    ) {
        this(orderService, orderRepository, paymentRepository, paymentAuditService,
                webhookEventRepository, razorpayGateway, reservationMinutes, null);
    }

    @Autowired
    public PaymentService(
            OrderService orderService,
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            PaymentAuditService paymentAuditService,
            PaymentWebhookEventRepository webhookEventRepository,
            RazorpayGateway razorpayGateway,
            @Value("${app.payments.expiration-minutes:15}") long reservationMinutes,
            NotificationService notifications
    ) {
        this.orderService = orderService;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.paymentAuditService = paymentAuditService;
        this.webhookEventRepository = webhookEventRepository;
        this.razorpayGateway = razorpayGateway;
        this.reservationMinutes = Math.max(1L, reservationMinutes);
        this.notifications = notifications;
    }

    /**
     * Initializes or retries a Razorpay payment order with backend-calculated INR paise amount.
     */
    @Transactional
    public CreatePaymentOrderResponse createRazorpayOrder(
            CreatePaymentOrderRequest request,
            User authenticatedUser
    ) {
        if (request.order() != null && request.order().paymentMethod() == PaymentMethod.COD) {
            throw new BadRequestException("Cash on Delivery orders must be placed via POST /api/orders.");
        }

        if (!razorpayGateway.isCheckoutConfigured()) {
            throw new BadRequestException(
                    "Razorpay Test Mode credentials are not configured on the backend."
            );
        }

        Instant nextExpiry = Instant.now().plus(Duration.ofMinutes(reservationMinutes));

        if (request.existingOrderNumber() != null && !request.existingOrderNumber().isBlank()) {
            String normalizedOrderNo = request.existingOrderNumber().trim().toUpperCase(Locale.ROOT);
            Order existingOrder = lockOrderWithDetails(normalizedOrderNo);
            assertOrderAccess(existingOrder, request.guestEmail(), authenticatedUser);
            return prepareRetryPaymentOrder(existingOrder, nextExpiry);
        }

        CreateOrderRequest orderRequest = request.order();
        if (orderRequest == null) {
            throw new BadRequestException("Order details are required to initiate payment.");
        }

        String idempotencyKey = normalizeOptional(orderRequest.idempotencyKey());
        if (idempotencyKey != null) {
            Optional<Order> existingByKey = orderRepository.findByIdempotencyKey(idempotencyKey);
            if (existingByKey.isPresent()) {
                Order lockedExisting = lockOrderWithDetails(existingByKey.get().getOrderNumber());
                String normalizedEmail = orderRequest.customerEmail().trim().toLowerCase(Locale.ROOT);
                orderService.validateIdempotencyOwnership(lockedExisting, normalizedEmail, authenticatedUser);
                return prepareRetryPaymentOrder(lockedExisting, nextExpiry);
            }
        }

        Order savedOrder = orderService.createPendingPaymentOrder(orderRequest, authenticatedUser, nextExpiry);
        return createGatewayAttempt(savedOrder, nextExpiry);
    }

    /**
     * Verifies Razorpay HMAC-SHA256 signature and marks payment/order as PAID + CONFIRMED once.
     */
    @Transactional
    public PaymentResponse verifyPayment(VerifyPaymentRequest request, User authenticatedUser) {
        String normalizedOrderNo = request.orderNumber().trim().toUpperCase(Locale.ROOT);
        String trimmedRzpOrderId = request.razorpayOrderId().trim();
        String trimmedRzpPaymentId = request.razorpayPaymentId().trim();
        String trimmedSignature = request.razorpaySignature().trim();

        Order lockedOrder = lockOrderWithDetails(normalizedOrderNo);
        assertOrderAccess(lockedOrder, request.customerEmail(), authenticatedUser);
        if (lockedOrder.getPaymentMethod() == PaymentMethod.COD) {
            throw new BadRequestException("Cash on Delivery orders cannot be verified as Razorpay payments.");
        }

        Payment payment = paymentRepository.findByRazorpayOrderId(trimmedRzpOrderId)
                .filter(candidate -> candidate.getOrder().getId().equals(lockedOrder.getId()))
                .orElseThrow(() -> new BadRequestException(
                        "Razorpay order ID does not match this ShopSphere order."
                ));

        if (lockedOrder.getPaymentStatus() == PaymentStatus.PAID) {
            if (trimmedRzpPaymentId.equals(payment.getRazorpayPaymentId())) {
                return buildPaymentResponse(
                        true,
                        true,
                        "Payment was already verified.",
                        payment,
                        lockedOrder
                );
            }
            throw new DuplicateResourceException(
                    "This order has already been paid under a different payment reference."
            );
        }

        if (lockedOrder.getStatus() == OrderStatus.CANCELLED) {
            throw new BadRequestException("Cannot verify payment for a cancelled order.");
        }

        Optional<Payment> existingPaymentByRzpId = paymentRepository.findByRazorpayPaymentId(trimmedRzpPaymentId);
        if (existingPaymentByRzpId.isPresent()
                && !existingPaymentByRzpId.get().getId().equals(payment.getId())) {
            throw new DuplicateResourceException(
                    "This Razorpay payment ID has already been applied to another payment attempt."
            );
        }

        boolean signatureValid = razorpayGateway.verifyPaymentSignature(
                trimmedRzpOrderId,
                trimmedRzpPaymentId,
                trimmedSignature
        );

        if (!signatureValid) {
            paymentAuditService.recordVerificationFailure(
                    lockedOrder.getOrderNumber(),
                    trimmedRzpOrderId,
                    trimmedRzpPaymentId,
                    "INVALID_SIGNATURE",
                    "Razorpay payment signature verification failed."
            );
            throw new BadRequestException(
                    "Invalid Razorpay payment signature. Payment was not verified."
            );
        }

        reconcileSplitAmounts(lockedOrder);
        Instant now = Instant.now();
        Order updatedOrder = confirmOrderAndSellerShipments(
                lockedOrder,
                payment,
                trimmedRzpPaymentId,
                trimmedSignature,
                now
        );

        return buildPaymentResponse(
                true,
                false,
                "Payment verified successfully.",
                payment,
                updatedOrder
        );
    }

    /**
     * Records a failed or user-cancelled Razorpay attempt without marking the order PAID.
     */
    @Transactional
    public PaymentResponse recordPaymentFailure(
            RecordPaymentFailureRequest request,
            User authenticatedUser
    ) {
        String normalizedOrderNo = request.orderNumber().trim().toUpperCase(Locale.ROOT);
        Order lockedOrder = lockOrderWithDetails(normalizedOrderNo);
        assertOrderAccess(lockedOrder, request.customerEmail(), authenticatedUser);
        if (lockedOrder.getPaymentMethod() == PaymentMethod.COD) {
            throw new BadRequestException("Cash on Delivery orders cannot be marked as failed Razorpay payments.");
        }

        if (lockedOrder.getPaymentStatus() == PaymentStatus.PAID) {
            throw new DuplicateResourceException("This order has already been paid.");
        }
        if (lockedOrder.getStatus() == OrderStatus.CANCELLED) {
            throw new BadRequestException("Order has already been cancelled.");
        }

        PaymentStatus outcome = request.cancelled() ? PaymentStatus.CANCELLED : PaymentStatus.FAILED;
        Payment payment = resolveTargetPaymentForFailure(lockedOrder, request.razorpayOrderId());

        if (payment != null && payment.getStatus() != PaymentStatus.PAID) {
            if (request.razorpayPaymentId() != null && !request.razorpayPaymentId().isBlank()) {
                payment.setRazorpayPaymentId(request.razorpayPaymentId().trim());
            }
            payment.setStatus(outcome);
            payment.setFailureCode(sanitizeCode(
                    request.errorCode(),
                    request.cancelled() ? "PAYMENT_CANCELLED" : "PAYMENT_FAILED"
            ));
            payment.setFailureReason(sanitizeReason(
                    request.errorDescription(),
                    request.cancelled()
                            ? "Payment was cancelled by the customer."
                            : "Payment attempt failed."
            ));
            paymentRepository.save(payment);
        }

        lockedOrder.setPaymentStatus(outcome);
        Order updatedOrder = orderRepository.save(lockedOrder);
        if (notifications != null) {
            notifications.paymentChanged(updatedOrder, outcome);
        }

        String message = request.cancelled()
                ? "Payment was cancelled. You can retry payment before your reservation expires."
                : "Payment failed. No amount was captured for this order; please retry.";
        return buildPaymentResponse(false, false, message, payment, updatedOrder);
    }

    /**
     * Explicitly cancels an unpaid PENDING_PAYMENT order and restores reserved inventory once.
     */
    @Transactional
    public OrderResponse cancelPendingOrder(
            String orderNumber,
            String guestEmail,
            User authenticatedUser
    ) {
        if (orderNumber == null || orderNumber.isBlank()) {
            throw new BadRequestException("Order number is required.");
        }
        Order lockedOrder = lockOrderWithDetails(orderNumber.trim().toUpperCase(Locale.ROOT));
        assertOrderAccess(lockedOrder, guestEmail, authenticatedUser);

        if (lockedOrder.getPaymentStatus() == PaymentStatus.PAID
                || lockedOrder.getStatus() == OrderStatus.CONFIRMED
                || lockedOrder.getStatus() == OrderStatus.PLACED) {
            throw new BadRequestException("Confirmed or paid orders cannot be cancelled via checkout.");
        }

        if (lockedOrder.getStatus() == OrderStatus.CANCELLED) {
            return OrderMapper.toResponse(lockedOrder);
        }

        paymentAuditService.restoreInventoryAndCancelOrder(
                lockedOrder,
                "Cancelled by customer from checkout"
        );
        return OrderMapper.toResponse(lockedOrder);
    }

    /**
     * Processes signed Razorpay webhooks (payment.captured, order.paid, payment.failed) idempotently.
     */
    @Transactional
    public String processWebhook(String rawPayload, String signatureHeader) {
        return processWebhook(rawPayload, signatureHeader, null);
    }

    /**
     * Processes signed Razorpay webhooks with optional X-Razorpay-Event-Id replay deduplication.
     */
    @Transactional
    public String processWebhook(String rawPayload, String signatureHeader, String eventIdHeader) {
        if (!razorpayGateway.isWebhookConfigured()) {
            throw new BadRequestException("Razorpay webhook secret is not configured.");
        }
        if (!razorpayGateway.verifyWebhookSignature(rawPayload, signatureHeader)) {
            throw new BadRequestException("Invalid Razorpay webhook signature.");
        }

        JSONObject root;
        try {
            root = new JSONObject(rawPayload);
        } catch (JSONException ex) {
            throw new BadRequestException("Malformed webhook JSON payload.");
        }

        String event = root.optString("event", "");
        String normalizedEventId = normalizeWebhookEventId(eventIdHeader, root);
        if (normalizedEventId != null
                && webhookEventRepository != null
                && webhookEventRepository.existsByEventId(normalizedEventId)) {
            return "Webhook ignored (duplicate event)";
        }

        JSONObject payloadObj = root.optJSONObject("payload");
        JSONObject paymentEntity = payloadObj != null && payloadObj.optJSONObject("payment") != null
                ? payloadObj.getJSONObject("payment").optJSONObject("entity")
                : null;

        if (paymentEntity == null) {
            recordWebhookEvent(normalizedEventId, event, null, null, "Webhook acknowledged (no payment entity)");
            return "Webhook acknowledged (no payment entity)";
        }

        String razorpayOrderId = paymentEntity.optString("order_id", "").trim();
        String razorpayPaymentId = paymentEntity.optString("id", "").trim();
        if (razorpayOrderId.isEmpty()) {
            recordWebhookEvent(normalizedEventId, event, null, razorpayPaymentId, "Webhook acknowledged (missing order_id)");
            return "Webhook acknowledged (missing order_id)";
        }

        Optional<Payment> paymentOpt = paymentRepository.findByRazorpayOrderId(razorpayOrderId);
        if (paymentOpt.isEmpty()) {
            recordWebhookEvent(normalizedEventId, event, razorpayOrderId, razorpayPaymentId, "Webhook ignored (unknown Razorpay order ID)");
            return "Webhook ignored (unknown Razorpay order ID)";
        }

        Order lockedOrder = lockOrderWithDetails(paymentOpt.get().getOrder().getOrderNumber());
        Payment payment = paymentRepository.findByRazorpayOrderId(razorpayOrderId).orElseThrow();

        if ("payment.captured".equals(event) || "order.paid".equals(event)) {
            long reportedAmount = paymentEntity.optLong("amount", -1L);
            if (reportedAmount >= 0 && reportedAmount != payment.getAmountPaise()) {
                throw new BadRequestException("Webhook payment amount does not match order amount.");
            }
            if (lockedOrder.getStatus() == OrderStatus.CANCELLED) {
                payment.flagManualReview(
                        "Late Razorpay capture webhook (" + event + ") arrived after order cancellation; manual refund review required."
                );
                if (!razorpayPaymentId.isEmpty() && payment.getRazorpayPaymentId() == null) {
                    payment.setRazorpayPaymentId(razorpayPaymentId);
                }
                paymentRepository.save(payment);
                log.warn("Late Razorpay webhook {} received for cancelled order {} (rzpOrderId={}). Flagged for manual review.",
                        event, lockedOrder.getOrderNumber(), razorpayOrderId);
                String outcome = "Webhook flagged (late capture after cancellation)";
                recordWebhookEvent(normalizedEventId, event, razorpayOrderId, razorpayPaymentId, outcome);
                return outcome;
            }
            if (lockedOrder.getPaymentStatus() != PaymentStatus.PAID) {
                reconcileSplitAmounts(lockedOrder);
                confirmOrderAndSellerShipments(
                        lockedOrder,
                        payment,
                        razorpayPaymentId.isEmpty() ? null : razorpayPaymentId,
                        null,
                        Instant.now()
                );
            }
            String outcome = "Webhook processed (" + event + ")";
            recordWebhookEvent(normalizedEventId, event, razorpayOrderId, razorpayPaymentId, outcome);
            return outcome;
        }

        if ("payment.failed".equals(event) && lockedOrder.getPaymentStatus() != PaymentStatus.PAID) {
            if (!razorpayPaymentId.isEmpty()) {
                payment.setRazorpayPaymentId(razorpayPaymentId);
            }
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureCode(sanitizeCode(paymentEntity.optString("error_code", null), "WEBHOOK_FAILED"));
            payment.setFailureReason(sanitizeReason(paymentEntity.optString("error_description", null), "Payment failed via Razorpay webhook."));
            paymentRepository.save(payment);

            lockedOrder.setPaymentStatus(PaymentStatus.FAILED);
            Order failedOrder = orderRepository.save(lockedOrder);
            if (notifications != null) {
                notifications.paymentChanged(failedOrder, PaymentStatus.FAILED);
            }
            String outcome = "Webhook processed (payment.failed)";
            recordWebhookEvent(normalizedEventId, event, razorpayOrderId, razorpayPaymentId, outcome);
            return outcome;
        }

        String outcome = "Webhook ignored (" + event + ")";
        recordWebhookEvent(normalizedEventId, event, razorpayOrderId, razorpayPaymentId, outcome);
        return outcome;
    }

    @Transactional
    public int releaseExpiredPendingOrders() {
        List<Order> expiredOrders = orderRepository.findExpiredPendingOrdersForUpdate(
                OrderStatus.PENDING_PAYMENT,
                Instant.now()
        );
        int count = 0;
        for (Order order : expiredOrders) {
            Hibernate.initialize(order.getItems());
            Hibernate.initialize(order.getSellerOrders());
            for (SellerOrder subOrder : order.getSellerOrders()) {
                Hibernate.initialize(subOrder.getItems());
            }
            paymentAuditService.restoreInventoryAndCancelOrder(order, "Payment reservation timed out");
            count++;
        }
        return count;
    }

    private CreatePaymentOrderResponse prepareRetryPaymentOrder(Order order, Instant nextExpiry) {
        if (order.getPaymentMethod() == PaymentMethod.COD) {
            throw new BadRequestException("Cash on Delivery orders do not require online Razorpay payment.");
        }
        if (order.getPaymentStatus() == PaymentStatus.PAID
                || order.getStatus() == OrderStatus.CONFIRMED
                || order.getStatus() == OrderStatus.PLACED) {
            throw new DuplicateResourceException("This order has already been paid.");
        }
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new BadRequestException("This order was cancelled. Please create a new checkout order.");
        }
        if (order.getPaymentExpiresAt() != null && order.getPaymentExpiresAt().isBefore(Instant.now())) {
            paymentAuditService.cancelExpiredOrderIfNeeded(order.getOrderNumber());
            throw new BadRequestException(
                    "Your payment window expired and reserved stock was released. Please start checkout again."
            );
        }

        Optional<Payment> latestOpt = paymentRepository.findTopByOrderIdOrderByCreatedAtDesc(order.getId());
        if (latestOpt.isPresent() && latestOpt.get().getStatus() == PaymentStatus.PENDING) {
            Payment pendingAttempt = latestOpt.get();
            order.setPaymentExpiresAt(nextExpiry);
            Order savedOrder = orderRepository.save(order);
            return new CreatePaymentOrderResponse(
                    OrderMapper.toResponse(savedOrder),
                    razorpayGateway.getPublicKeyId(),
                    pendingAttempt.getRazorpayOrderId(),
                    pendingAttempt.getAmountPaise(),
                    pendingAttempt.getCurrency(),
                    pendingAttempt.getProvider(),
                    savedOrder.getPaymentExpiresAt()
            );
        }

        return createGatewayAttempt(order, nextExpiry);
    }

    private CreatePaymentOrderResponse createGatewayAttempt(Order order, Instant nextExpiry) {
        reconcileSplitAmounts(order);
        long amountPaise = toPaise(order.getTotalAmount());
        String razorpayOrderId = razorpayGateway.createOrder(
                amountPaise,
                CURRENCY_INR,
                order.getOrderNumber()
        );

        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setProvider("RAZORPAY");
        payment.setPaymentMethod(PaymentMethod.RAZORPAY);
        payment.setRazorpayOrderId(razorpayOrderId);
        payment.setAmountInr(order.getTotalAmount());
        payment.setAmountPaise(amountPaise);
        payment.setCurrency(CURRENCY_INR);
        payment.setStatus(PaymentStatus.PENDING);
        paymentRepository.save(payment);

        order.setPaymentMethod(PaymentMethod.RAZORPAY);
        order.setPaymentStatus(PaymentStatus.PENDING);
        order.setPaymentExpiresAt(nextExpiry);
        Order savedOrder = orderRepository.save(order);

        return new CreatePaymentOrderResponse(
                OrderMapper.toResponse(savedOrder),
                razorpayGateway.getPublicKeyId(),
                razorpayOrderId,
                amountPaise,
                CURRENCY_INR,
                "RAZORPAY",
                savedOrder.getPaymentExpiresAt()
        );
    }

    private Order confirmOrderAndSellerShipments(
            Order lockedOrder,
            Payment payment,
            String razorpayPaymentId,
            String razorpaySignature,
            Instant now
    ) {
        if (razorpayPaymentId != null && !razorpayPaymentId.isBlank()) {
            payment.setRazorpayPaymentId(razorpayPaymentId);
        }
        if (razorpaySignature != null && !razorpaySignature.isBlank()) {
            payment.setRazorpaySignature(razorpaySignature);
        }
        payment.setStatus(PaymentStatus.PAID);
        payment.setFailureCode(null);
        payment.setFailureReason(null);
        payment.setVerifiedAt(now);

        lockedOrder.setPaymentStatus(PaymentStatus.PAID);
        lockedOrder.setPaidAt(now);
        lockedOrder.setPaymentExpiresAt(null);

        Hibernate.initialize(lockedOrder.getSellerOrders());
        if (lockedOrder.getSellerOrders().isEmpty()) {
            lockedOrder.setStatus(OrderStatus.CONFIRMED);
        } else {
            for (SellerOrder subOrder : lockedOrder.getSellerOrders()) {
                if (subOrder.getStatus() == OrderStatus.PENDING_PAYMENT || subOrder.getStatus() == OrderStatus.PLACED) {
                    OrderFulfillmentSupport.applySubOrderTransition(
                            subOrder,
                            OrderStatus.CONFIRMED,
                            null,
                            null,
                            null,
                            now
                    );
                }
            }
            OrderFulfillmentSupport.recalculateParentStatus(lockedOrder);
        }

        paymentRepository.save(payment);
        Order savedOrder = orderRepository.save(lockedOrder);
        if (notifications != null) {
            notifications.paymentChanged(savedOrder, PaymentStatus.PAID);
        }
        return savedOrder;
    }

    private void reconcileSplitAmounts(Order order) {
        if (order.getSellerOrders() == null || order.getSellerOrders().isEmpty()) {
            return;
        }
        BigDecimal splitTotal = order.getSellerOrders().stream()
                .map(SellerOrder::getSubtotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (order.getTotalAmount() == null || splitTotal.compareTo(order.getTotalAmount()) != 0) {
            throw new IllegalStateException(
                    "Split seller shipment subtotals do not reconcile with parent order total for "
                            + order.getOrderNumber()
            );
        }
    }

    private void recordWebhookEvent(
            String eventId,
            String eventType,
            String razorpayOrderId,
            String razorpayPaymentId,
            String outcome
    ) {
        if (eventId == null || webhookEventRepository == null) {
            return;
        }
        try {
            PaymentWebhookEvent eventRecord = new PaymentWebhookEvent();
            eventRecord.setEventId(eventId);
            eventRecord.setEventType(sanitizeCode(eventType, "UNKNOWN").substring(0, Math.min(sanitizeCode(eventType, "UNKNOWN").length(), 64)));
            eventRecord.setRazorpayOrderId(normalizeOptional(razorpayOrderId));
            eventRecord.setRazorpayPaymentId(normalizeOptional(razorpayPaymentId));
            eventRecord.setOutcome(outcome != null && outcome.length() > 120 ? outcome.substring(0, 120) : outcome);
            webhookEventRepository.saveAndFlush(eventRecord);
        } catch (DataIntegrityViolationException ignored) {
            // Concurrent duplicate event delivery already committed
        }
    }

    private static String normalizeWebhookEventId(String eventIdHeader, JSONObject root) {
        String candidate = normalizeOptional(eventIdHeader);
        if (candidate == null && root != null) {
            candidate = normalizeOptional(root.optString("event_id", null));
        }
        if (candidate == null) {
            return null;
        }
        return candidate.length() > 100 ? candidate.substring(0, 100) : candidate;
    }

    private Order lockOrderWithDetails(String orderNumber) {
        Order order = orderRepository.findByOrderNumberForUpdate(orderNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));
        Hibernate.initialize(order.getItems());
        Hibernate.initialize(order.getSellerOrders());
        for (SellerOrder subOrder : order.getSellerOrders()) {
            Hibernate.initialize(subOrder.getItems());
        }
        if (order.getUser() != null) {
            Hibernate.initialize(order.getUser());
        }
        return order;
    }

    private void assertOrderAccess(Order order, String guestEmail, User authenticatedUser) {
        if (authenticatedUser != null) {
            if (authenticatedUser.getRole() == Role.ADMIN) {
                return;
            }
            if (order.getUser() != null) {
                if (!order.getUser().getId().equals(authenticatedUser.getId())) {
                    throw new ForbiddenOperationException(
                            "You do not have permission to manage payments for this order."
                    );
                }
                return;
            }
            if (guestEmail == null || !order.getCustomerEmail().equalsIgnoreCase(guestEmail.trim())) {
                throw new ForbiddenOperationException(
                        "Matching checkout email is required for guest order payments."
                );
            }
            return;
        }

        if (order.getUser() != null) {
            throw new ForbiddenOperationException(
                    "Please sign in to the account that placed this order to complete payment."
            );
        }
        if (guestEmail == null || guestEmail.isBlank()
                || !order.getCustomerEmail().equalsIgnoreCase(guestEmail.trim())) {
            throw new ForbiddenOperationException(
                    "Matching checkout email is required for guest order payments."
            );
        }
    }

    private Payment resolveTargetPaymentForFailure(Order order, String razorpayOrderId) {
        if (razorpayOrderId != null && !razorpayOrderId.isBlank()) {
            Optional<Payment> byRzpOrder = paymentRepository.findByRazorpayOrderId(razorpayOrderId.trim());
            if (byRzpOrder.isPresent() && byRzpOrder.get().getOrder().getId().equals(order.getId())) {
                return byRzpOrder.get();
            }
        }
        return paymentRepository.findTopByOrderIdOrderByCreatedAtDesc(order.getId()).orElse(null);
    }

    private static PaymentResponse buildPaymentResponse(
            boolean verified,
            boolean alreadyProcessed,
            String message,
            Payment payment,
            Order order
    ) {
        return new PaymentResponse(
                verified,
                alreadyProcessed,
                message,
                payment != null ? payment.getRazorpayOrderId() : null,
                payment != null ? payment.getRazorpayPaymentId() : null,
                order.getPaymentStatus(),
                payment != null ? payment.getAmountPaise() : toPaise(order.getTotalAmount()),
                payment != null ? payment.getCurrency() : CURRENCY_INR,
                payment != null ? payment.getVerifiedAt() : order.getPaidAt(),
                OrderMapper.toResponse(order)
        );
    }

    private static long toPaise(BigDecimal amountInr) {
        if (amountInr == null || amountInr.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Order amount must be greater than zero.");
        }
        return amountInr.multiply(PAISE_MULTIPLIER).longValueExact();
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String sanitizeCode(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String trimmed = value.trim();
        return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
    }

    private static String sanitizeReason(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String trimmed = value.trim();
        return trimmed.length() > 500 ? trimmed.substring(0, 500) : trimmed;
    }
}
