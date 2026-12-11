package com.ecommerce.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "return_request_events", indexes = @Index(name = "idx_return_events_request_created", columnList = "return_request_id, created_at"))
public class ReturnRequestEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "return_request_id", nullable = false, updatable = false) private ReturnRequest returnRequest;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "actor_user_id", nullable = false, updatable = false) private User actor;
    @Column(name = "event_type", nullable = false, length = 32, updatable = false) private String eventType;
    @Column(nullable = false, length = 1000, updatable = false) private String reason;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    protected ReturnRequestEvent() {}
    public ReturnRequestEvent(ReturnRequest request, User actor, String eventType, String reason, Instant now) {
        this.returnRequest=request; this.actor=actor; this.eventType=eventType; this.reason=reason; this.createdAt=now;
    }
}
