package com.ecommerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "payment_review_resolutions", uniqueConstraints = @UniqueConstraint(
        name = "uk_payment_review_resolutions_cycle", columnNames = {"payment_id", "review_cycle"}))
public class PaymentReviewResolution {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false, updatable = false)
    private Payment payment;
    @Column(name = "review_cycle", nullable = false, updatable = false)
    private Integer reviewCycle;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "resolved_by_user_id", nullable = false, updatable = false)
    private User resolvedBy;
    @Column(name = "resolution_note", nullable = false, updatable = false, length = 500)
    private String resolutionNote;
    @CreationTimestamp @Column(name = "resolved_at", nullable = false, updatable = false)
    private Instant resolvedAt;

    protected PaymentReviewResolution() {}
    public PaymentReviewResolution(Payment payment, Integer reviewCycle, User resolvedBy, String resolutionNote) {
        this.payment = payment; this.reviewCycle = reviewCycle; this.resolvedBy = resolvedBy;
        this.resolutionNote = resolutionNote;
    }
    public Long getId() { return id; }
    public Payment getPayment() { return payment; }
    public Integer getReviewCycle() { return reviewCycle; }
    public User getResolvedBy() { return resolvedBy; }
    public String getResolutionNote() { return resolutionNote; }
    public Instant getResolvedAt() { return resolvedAt; }
}
