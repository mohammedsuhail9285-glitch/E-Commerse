package com.ecommerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "seller_payouts", uniqueConstraints = {
        @UniqueConstraint(name = "uk_seller_payouts_request_reference", columnNames = "request_reference"),
        @UniqueConstraint(name = "uk_seller_payouts_transfer_reference", columnNames = "bank_transfer_reference")
}, indexes = {
        @Index(name = "idx_seller_payouts_seller_status", columnList = "seller_id, status"),
        @Index(name = "idx_seller_payouts_created_at", columnList = "created_at")
})
public class SellerPayout {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "seller_id", nullable = false, updatable = false)
    private Seller seller;
    @Column(name = "requested_amount", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal requestedAmount;
    @Column(name = "currency", nullable = false, updatable = false, length = 3)
    private String currency = "INR";
    @Enumerated(EnumType.STRING) @Column(name = "status", nullable = false, length = 16)
    private SellerPayoutStatus status = SellerPayoutStatus.CREATED;
    @Column(name = "request_reference", nullable = false, updatable = false, length = 160)
    private String requestReference;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "created_by_user_id", nullable = false, updatable = false)
    private User createdBy;
    @Column(name = "reviewed_at") private Instant reviewedAt;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "reviewed_by_user_id") private User reviewedBy;
    @Column(name = "rejection_reason", length = 500) private String rejectionReason;
    @Column(name = "paid_at") private Instant paidAt;
    @Column(name = "bank_transfer_reference", length = 160) private String bankTransferReference;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "payment_recorded_by_user_id") private User paymentRecordedBy;

    protected SellerPayout() {}
    public SellerPayout(Seller seller, BigDecimal requestedAmount, String requestReference, User createdBy, Instant now) {
        this.seller = seller; this.requestedAmount = requestedAmount; this.requestReference = requestReference;
        this.createdBy = createdBy; this.createdAt = now;
    }
    public void approve(User admin, Instant now) {
        requireStatus(SellerPayoutStatus.CREATED); status = SellerPayoutStatus.APPROVED;
        reviewedBy = admin; reviewedAt = now;
    }
    public void reject(User admin, String reason, Instant now) {
        requireStatus(SellerPayoutStatus.CREATED);
        if (reason == null || reason.isBlank()) throw new IllegalArgumentException("Rejection reason is required.");
        status = SellerPayoutStatus.REJECTED; reviewedBy = admin; reviewedAt = now; rejectionReason = reason.trim();
    }
    public void markPaid(User admin, String transferReference, Instant paidAt) {
        requireStatus(SellerPayoutStatus.APPROVED);
        if (transferReference == null || transferReference.isBlank()) throw new IllegalArgumentException("Transfer reference is required.");
        status = SellerPayoutStatus.PAID; this.paymentRecordedBy = admin;
        this.bankTransferReference = transferReference.trim(); this.paidAt = paidAt;
    }
    private void requireStatus(SellerPayoutStatus expected) {
        if (status != expected) throw new IllegalStateException("Invalid payout transition from " + status + ".");
    }
    public Long getId() { return id; }
    public Seller getSeller() { return seller; }
    public BigDecimal getRequestedAmount() { return requestedAmount; }
    public String getCurrency() { return currency; }
    public SellerPayoutStatus getStatus() { return status; }
    public String getRequestReference() { return requestReference; }
    public Instant getCreatedAt() { return createdAt; }
    public User getCreatedBy() { return createdBy; }
    public Instant getReviewedAt() { return reviewedAt; }
    public User getReviewedBy() { return reviewedBy; }
    public String getRejectionReason() { return rejectionReason; }
    public Instant getPaidAt() { return paidAt; }
    public String getBankTransferReference() { return bankTransferReference; }
    public User getPaymentRecordedBy() { return paymentRecordedBy; }
}
