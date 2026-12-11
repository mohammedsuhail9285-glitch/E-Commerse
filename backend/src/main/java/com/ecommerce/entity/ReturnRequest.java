package com.ecommerce.entity;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "return_requests", indexes = {
        @Index(name = "idx_return_requests_customer_created", columnList = "customer_user_id, created_at"),
        @Index(name = "idx_return_requests_seller_order", columnList = "seller_order_id, created_at"),
        @Index(name = "idx_return_requests_status_created", columnList = "status, created_at")
})
public class ReturnRequest {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "seller_order_id", nullable = false, updatable = false) private SellerOrder sellerOrder;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "customer_user_id", nullable = false, updatable = false) private User customer;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private ReturnReason reason;
    @Column(nullable = false, length = 1000) private String description;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 24) private ReturnStatus status = ReturnStatus.REQUESTED;
    @Column(name = "admin_decision_reason", length = 1000) private String adminDecisionReason;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "decided_by_user_id") private User decidedBy;
    @Column(name = "decided_at") private Instant decidedAt;
    @Column(name = "received_at") private Instant receivedAt;
    @Column(name = "inspected_at") private Instant inspectedAt;
    @Column(name = "inspection_notes", length = 1000) private String inspectionNotes;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    protected ReturnRequest() {}
    public ReturnRequest(SellerOrder sellerOrder, User customer, ReturnReason reason, String description) {
        this.sellerOrder = sellerOrder; this.customer = customer; this.reason = reason; this.description = description;
    }
    public void decide(User admin, boolean approve, String reason, Instant now) {
        if (status != ReturnStatus.REQUESTED) throw new IllegalStateException("Return request is no longer awaiting a decision.");
        if (reason == null || reason.isBlank()) throw new IllegalArgumentException("A decision reason is required.");
        status = approve ? ReturnStatus.APPROVED : ReturnStatus.REJECTED;
        decidedBy = admin; decidedAt = now; adminDecisionReason = reason.trim();
    }
    public void receive(Instant now) { transition(ReturnStatus.APPROVED, ReturnStatus.RECEIVED); receivedAt = now; }
    public void inspect(String notes, Instant now) {
        if (status != ReturnStatus.RECEIVED) throw new IllegalStateException("Only received returns can be inspected.");
        if (notes == null || notes.isBlank()) throw new IllegalArgumentException("Inspection notes are required.");
        status = ReturnStatus.INSPECTED; inspectionNotes = notes.trim(); inspectedAt = now;
    }
    public void beginRefund() { transition(ReturnStatus.INSPECTED, ReturnStatus.REFUND_PENDING); }
    public void refundProcessed() { transition(ReturnStatus.REFUND_PENDING, ReturnStatus.REFUNDED); }
    public void cancel() { transition(ReturnStatus.REQUESTED, ReturnStatus.CANCELLED); }
    private void transition(ReturnStatus expected, ReturnStatus next) {
        if (status != expected) throw new IllegalStateException("Invalid return transition from " + status + ".");
        status = next;
    }
    public Long getId() { return id; }
    public SellerOrder getSellerOrder() { return sellerOrder; }
    public User getCustomer() { return customer; }
    public ReturnReason getReason() { return reason; }
    public String getDescription() { return description; }
    public ReturnStatus getStatus() { return status; }
    public String getAdminDecisionReason() { return adminDecisionReason; }
    public User getDecidedBy() { return decidedBy; }
    public Instant getDecidedAt() { return decidedAt; }
    public Instant getReceivedAt() { return receivedAt; }
    public Instant getInspectedAt() { return inspectedAt; }
    public String getInspectionNotes() { return inspectionNotes; }
    public Instant getCreatedAt() { return createdAt; }
}
