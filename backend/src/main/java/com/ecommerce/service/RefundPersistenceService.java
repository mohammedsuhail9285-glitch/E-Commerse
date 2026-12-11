package com.ecommerce.service;

import com.ecommerce.dto.RefundResponse;
import com.ecommerce.entity.*;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefundPersistenceService {
    private final RefundRepository refunds;
    private final ReturnRequestRepository returns;
    private final ReturnRequestEventRepository events;
    private final PaymentRepository payments;
    private final UserRepository users;
    private final SellerFinancialService financial;
    private final NotificationService notifications;

    public RefundPersistenceService(RefundRepository refunds, ReturnRequestRepository returns,
            ReturnRequestEventRepository events, PaymentRepository payments, UserRepository users,
            SellerFinancialService financial) {
        this(refunds, returns, events, payments, users, financial, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public RefundPersistenceService(RefundRepository refunds, ReturnRequestRepository returns,
            ReturnRequestEventRepository events, PaymentRepository payments, UserRepository users,
            SellerFinancialService financial, NotificationService notifications) {
        this.refunds = refunds;
        this.returns = returns;
        this.events = events;
        this.payments = payments;
        this.users = users;
        this.financial = financial;
        this.notifications = notifications;
    }

    @Transactional
    public RefundResponse prepare(Long returnId, BigDecimal rawAmount, Long adminId) {
        User admin = activeAdmin(adminId);
        ReturnRequest request = returns.findByIdForUpdate(returnId)
                .orElseThrow(() -> new ResourceNotFoundException("Return request not found."));
        if (request.getStatus() != ReturnStatus.INSPECTED)
            throw new IllegalStateException("Refund requires completed return inspection.");
        if (refunds.findByReturnRequestId(returnId).isPresent())
            throw new IllegalStateException("A refund record already exists for this return.");

        BigDecimal amount = rawAmount.setScale(2, RoundingMode.UNNECESSARY);
        SellerOrder shipment = request.getSellerOrder();
        if (amount.signum() <= 0 || amount.compareTo(shipment.getSubtotalAmount()) > 0)
            throw new IllegalArgumentException("Refund amount must be positive and no greater than this seller shipment subtotal.");

        RefundMethod method;
        if (shipment.getParentOrder().getPaymentMethod() == PaymentMethod.COD) {
            if (shipment.getStatus() != OrderStatus.DELIVERED)
                throw new IllegalStateException("COD collection refund requires a delivered shipment.");
            method = RefundMethod.COD_MANUAL;
        } else {
            if (shipment.getParentOrder().getPaymentStatus() != PaymentStatus.PAID)
                throw new IllegalStateException("Only confirmed Razorpay payments can be refunded.");
            Payment payment = payments.findTopByOrderIdOrderByCreatedAtDesc(
                    shipment.getParentOrder().getId()).orElseThrow(
                            () -> new IllegalStateException("Confirmed payment record is unavailable."));
            if (payment.getRazorpayPaymentId() == null || payment.getRazorpayPaymentId().isBlank())
                throw new IllegalStateException("Confirmed Razorpay payment reference is unavailable.");
            method = RefundMethod.RAZORPAY;
        }

        request.beginRefund();
        Refund refund = refunds.saveAndFlush(new Refund(request, amount, method,
                "shopsphere-return:" + returnId, admin, Instant.now()));
        events.save(new ReturnRequestEvent(request, admin, "REFUND_INITIATED",
                "Amount " + amount.toPlainString() + " INR", Instant.now()));
        notifyRefundChanged(refund, "INITIATED");
        return response(refund);
    }

    @Transactional
    public RefundSubmission markProcessing(Long id) {
        Refund refund = locked(id);
        if (refund.getMethod() != RefundMethod.RAZORPAY)
            throw new IllegalStateException("Only Razorpay refunds can be submitted to the provider.");
        refund.processing();
        refunds.save(refund);

        Payment payment = payments.findTopByOrderIdOrderByCreatedAtDesc(
                refund.getReturnRequest().getSellerOrder().getParentOrder().getId())
                .orElseThrow(() -> new IllegalStateException("Confirmed payment record is unavailable."));
        if (payment.getRazorpayPaymentId() == null || payment.getRazorpayPaymentId().isBlank())
            throw new IllegalStateException("Confirmed Razorpay payment reference is unavailable.");
        long amountPaise = refund.getAmount().movePointRight(2).longValueExact();
        return new RefundSubmission(refund.getId(), payment.getRazorpayPaymentId(), amountPaise,
                refund.getIdempotencyKey());
    }

    @Transactional
    public RefundResponse recordProvider(Long id, RazorpayGateway.RefundResult result, Long adminId) {
        activeAdmin(adminId);
        Refund refund = locked(id);
        if (refund.getStatus() == RefundStatus.PROCESSED || refund.getStatus() == RefundStatus.FAILED)
            return response(refund);

        String providerStatus = result.status() == null ? "pending" : result.status().toLowerCase(java.util.Locale.ROOT);
        RefundStatus mapped = switch (providerStatus) {
            case "processed" -> RefundStatus.PROCESSED;
            case "failed" -> RefundStatus.FAILED;
            case "pending" -> RefundStatus.PROCESSING;
            default -> RefundStatus.UNKNOWN;
        };
        refund.recordProvider(result.refundId(), mapped);
        refunds.save(refund);
        notifyRefundChanged(refund, mapped.name());
        if (mapped == RefundStatus.PROCESSED) settle(refund, adminId);
        return response(refund);
    }

    @Transactional
    public RefundResponse markUnknown(Long id, String reason) {
        Refund refund = locked(id);
        if (refund.getStatus() != RefundStatus.PROCESSING && refund.getStatus() != RefundStatus.UNKNOWN)
            return response(refund);
        refund.providerResult(RefundStatus.UNKNOWN, reason, Instant.now());
        refunds.save(refund);
        notifyRefundChanged(refund, "UNKNOWN");
        return response(refund);
    }

    @Transactional(readOnly = true)
    public ReconciliationDetails reconciliationDetails(Long id, Long adminId) {
        activeAdmin(adminId);
        Refund refund = refunds.findById(id).orElseThrow(() -> new ResourceNotFoundException("Refund not found."));
        String paymentId = null;
        if (refund.getMethod() == RefundMethod.RAZORPAY
                && refund.getStatus() != RefundStatus.PROCESSED
                && refund.getStatus() != RefundStatus.FAILED) {
            Payment payment = payments.findTopByOrderIdOrderByCreatedAtDesc(
                    refund.getReturnRequest().getSellerOrder().getParentOrder().getId())
                    .orElseThrow(() -> new IllegalStateException("Confirmed payment record is unavailable."));
            paymentId = payment.getRazorpayPaymentId();
        }
        return new ReconciliationDetails(response(refund), paymentId, refund.getIdempotencyKey());
    }

    @Transactional
    public RefundResponse confirmCod(Long id, String evidence, Long adminId) {
        User admin = activeAdmin(adminId);
        Refund refund = locked(id);
        refund.confirmManual(admin, evidence, Instant.now());
        refunds.save(refund);
        settle(refund, adminId);
        notifyRefundChanged(refund, "PROCESSED");
        return response(refund);
    }

    @Transactional(readOnly = true)
    public RefundResponse find(Long returnId) {
        return refunds.findByReturnRequestId(returnId).map(this::response)
                .orElseThrow(() -> new ResourceNotFoundException("Refund not found."));
    }

    @Transactional(readOnly = true)
    public RefundResponse findForCustomer(Long returnId, Long customerId) {
        ReturnRequest request = returns.findByIdAndCustomerId(returnId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Return request not found."));
        return refunds.findByReturnRequestId(request.getId()).map(this::response)
                .orElseThrow(() -> new ResourceNotFoundException("Refund not found."));
    }

    private void settle(Refund refund, Long adminId) {
        ReturnRequest request = returns.findByIdForUpdate(refund.getReturnRequest().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Return request not found."));
        if (request.getStatus() == ReturnStatus.REFUND_PENDING) request.refundProcessed();
        else if (request.getStatus() != ReturnStatus.REFUNDED)
            throw new IllegalStateException("Return must be pending refund settlement.");
        financial.recordRefundAdjustment(refund, adminId);
        events.save(new ReturnRequestEvent(request, refund.getInitiatedBy(), "REFUND_PROCESSED",
                "Refund confirmed: " + refund.getAmount() + " INR", Instant.now()));
        notifyRefundChanged(refund, "PROCESSED");
    }

    private void notifyRefundChanged(Refund refund, String eventName) {
        if (notifications != null) notifications.refundChanged(refund, eventName);
    }

    private Refund locked(Long id) {
        return refunds.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException("Refund not found."));
    }

    private User activeAdmin(Long id) {
        User user = users.findById(id).orElseThrow(() -> new ResourceNotFoundException("Administrator not found."));
        if (user.getRole() != Role.ADMIN || !Boolean.TRUE.equals(user.getActive()))
            throw new SecurityException("Active administrator access is required.");
        return user;
    }

    private RefundResponse response(Refund refund) {
        return new RefundResponse(refund.getId(), refund.getReturnRequest().getId(), refund.getAmount(),
                refund.getMethod(), refund.getStatus(), refund.getProviderRefundId(),
                refund.getEvidenceReference(), refund.getFailureReason(), refund.getInitiatedAt(),
                refund.getConfirmedAt());
    }

    public record RefundSubmission(Long refundId, String paymentId, long amountPaise, String idempotencyKey) {}
    public record ReconciliationDetails(RefundResponse refund, String paymentId, String idempotencyKey) {}
}
