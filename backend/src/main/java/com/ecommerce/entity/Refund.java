package com.ecommerce.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "refunds")
public class Refund {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "return_request_id", nullable = false, unique = true, updatable = false) private ReturnRequest returnRequest;
    @Column(nullable = false, precision = 12, scale = 2) private BigDecimal amount;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 24) private RefundMethod method;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 24) private RefundStatus status;
    @Column(name = "provider_refund_id", unique = true, length = 100) private String providerRefundId;
    @Column(name = "idempotency_key", nullable = false, unique = true, length = 160) private String idempotencyKey;
    @Column(name = "evidence_reference", length = 200) private String evidenceReference;
    @Column(name = "failure_reason", length = 500) private String failureReason;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "initiated_by_user_id", nullable = false) private User initiatedBy;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "confirmed_by_user_id") private User confirmedBy;
    @Column(name = "initiated_at", nullable = false) private Instant initiatedAt;
    @Column(name = "confirmed_at") private Instant confirmedAt;
    protected Refund() {}
    public Refund(ReturnRequest request, BigDecimal amount, RefundMethod method, String key, User actor, Instant now) {
        this.returnRequest=request; this.amount=amount; this.method=method; this.idempotencyKey=key; this.initiatedBy=actor; this.initiatedAt=now; this.status=RefundStatus.PENDING;
    }
    public void processing() { if(status!=RefundStatus.PENDING) throw new IllegalStateException("Refund cannot be submitted in its current state."); status=RefundStatus.PROCESSING; }
    public void recordProvider(String id, RefundStatus providerStatus) { if(id==null||id.isBlank()) throw new IllegalArgumentException("Provider refund ID is required."); providerRefundId=id; status=providerStatus; }
    public void confirmManual(User admin,String evidence,Instant now) { if(method!=RefundMethod.COD_MANUAL || (status!=RefundStatus.PENDING && status!=RefundStatus.UNKNOWN)) throw new IllegalStateException("Manual COD refund cannot be confirmed in its current state."); if(evidence==null||evidence.isBlank()) throw new IllegalArgumentException("Evidence reference is required."); status=RefundStatus.PROCESSED; evidenceReference=evidence.trim(); confirmedBy=admin; confirmedAt=now; }
    public void providerResult(RefundStatus next,String failure,Instant now) { if(method!=RefundMethod.RAZORPAY) throw new IllegalStateException("Not a provider refund."); status=next; failureReason=failure; if(next==RefundStatus.PROCESSED){confirmedAt=now;} }
    public Long getId(){return id;} public ReturnRequest getReturnRequest(){return returnRequest;} public BigDecimal getAmount(){return amount;} public RefundMethod getMethod(){return method;} public RefundStatus getStatus(){return status;} public String getProviderRefundId(){return providerRefundId;} public String getIdempotencyKey(){return idempotencyKey;} public String getEvidenceReference(){return evidenceReference;} public String getFailureReason(){return failureReason;} public User getInitiatedBy(){return initiatedBy;} public Instant getInitiatedAt(){return initiatedAt;} public Instant getConfirmedAt(){return confirmedAt;}
}
