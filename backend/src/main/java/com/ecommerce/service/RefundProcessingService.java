package com.ecommerce.service;

import com.ecommerce.dto.RefundResponse;
import com.ecommerce.entity.RefundMethod;
import com.ecommerce.entity.RefundStatus;
import org.springframework.stereotype.Service;

@Service
public class RefundProcessingService {
    private final RefundPersistenceService persistence;
    private final RazorpayGateway gateway;

    public RefundProcessingService(RefundPersistenceService persistence, RazorpayGateway gateway) {
        this.persistence = persistence;
        this.gateway = gateway;
    }

    public RefundResponse initiate(Long returnId, java.math.BigDecimal amount, Long adminId) {
        RefundResponse pending = persistence.prepare(returnId, amount, adminId);
        if (pending.method() == RefundMethod.COD_MANUAL) return pending;
        return submit(persistence.markProcessing(pending.id()), adminId);
    }

    public RefundResponse reconcile(Long refundId, Long adminId) {
        RefundPersistenceService.ReconciliationDetails details = persistence.reconciliationDetails(refundId, adminId);
        RefundResponse current = details.refund();
        if (current.method() != RefundMethod.RAZORPAY
                || current.status() == RefundStatus.PROCESSED
                || current.status() == RefundStatus.FAILED) {
            return current;
        }
        if (current.status() == RefundStatus.PENDING) {
            return submit(persistence.markProcessing(refundId), adminId);
        }

        RazorpayGateway.RefundResult result = gateway.findRefundByIdempotencyKey(
                details.paymentId(), details.idempotencyKey());
        return result == null ? current : persistence.recordProvider(refundId, result, adminId);
    }

    public RefundResponse confirmCod(Long refundId, String evidence, Long adminId) {
        return persistence.confirmCod(refundId, evidence, adminId);
    }

    public RefundResponse find(Long returnId) {
        return persistence.find(returnId);
    }

    public RefundResponse findForCustomer(Long returnId, Long customerId) {
        return persistence.findForCustomer(returnId, customerId);
    }

    private RefundResponse submit(RefundPersistenceService.RefundSubmission submission, Long adminId) {
        RazorpayGateway.RefundResult result;
        try {
            result = gateway.createRefund(submission.paymentId(), submission.amountPaise(), submission.idempotencyKey());
        } catch (RuntimeException ex) {
            return persistence.markUnknown(submission.refundId(), safeMessage(ex));
        }
        return persistence.recordProvider(submission.refundId(), result, adminId);
    }

    private String safeMessage(RuntimeException ex) {
        String message = ex.getMessage();
        return message == null ? "Refund outcome is uncertain; reconcile with provider before retrying."
                : message.substring(0, Math.min(500, message.length()));
    }
}
