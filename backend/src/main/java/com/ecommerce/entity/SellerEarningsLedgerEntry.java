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
import org.hibernate.annotations.CreationTimestamp;

/** Append-only signed INR financial event. Positive values add to seller funds; negative values consume them. */
@Entity
@Table(name = "seller_earnings_ledger", uniqueConstraints = @UniqueConstraint(
        name = "uk_seller_earnings_ledger_idempotency", columnNames = "idempotency_key"), indexes = {
        @Index(name = "idx_seller_earnings_ledger_seller_created", columnList = "seller_id, created_at"),
        @Index(name = "idx_seller_earnings_ledger_seller_order", columnList = "seller_order_id"),
        @Index(name = "idx_seller_earnings_ledger_payout", columnList = "payout_id")
})
public class SellerEarningsLedgerEntry {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seller_id", nullable = false, updatable = false)
    private Seller seller;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "seller_order_id", updatable = false)
    private SellerOrder sellerOrder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payout_id", updatable = false)
    private SellerPayout payout;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "refund_id", updatable = false)
    private Refund refund;

    @Enumerated(EnumType.STRING) @Column(name = "entry_type", nullable = false, updatable = false, length = 32)
    private SellerEarningsEntryType entryType;
    @Column(name = "amount", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal amount;
    @Column(name = "currency", nullable = false, updatable = false, length = 3)
    private String currency = "INR";
    @Column(name = "source_event", nullable = false, updatable = false, length = 80)
    private String sourceEvent;
    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 160)
    private String idempotencyKey;
    @Column(name = "description", updatable = false, length = 500)
    private String description;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id", updatable = false)
    private User actor;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SellerEarningsLedgerEntry() {}

    public SellerEarningsLedgerEntry(Seller seller, SellerOrder sellerOrder, SellerPayout payout,
            SellerEarningsEntryType entryType, BigDecimal amount, String sourceEvent,
            String idempotencyKey, String description, User actor) {
        if (seller == null || (sellerOrder != null && !sameSeller(seller, sellerOrder.getSeller()))
                || (payout != null && !sameSeller(seller, payout.getSeller()))) {
            throw new IllegalArgumentException("Ledger seller must match its linked seller order or payout.");
        }
        this.seller = seller; this.sellerOrder = sellerOrder; this.payout = payout;
        this.entryType = entryType; this.amount = amount; this.sourceEvent = sourceEvent;
        this.idempotencyKey = idempotencyKey; this.description = description; this.actor = actor;
    }

    public SellerEarningsLedgerEntry(Seller seller, SellerOrder sellerOrder, SellerPayout payout,
            SellerEarningsEntryType entryType, BigDecimal amount, String sourceEvent,
            String idempotencyKey, String description, User actor, Refund refund) {
        this(seller, sellerOrder, payout, entryType, amount, sourceEvent, idempotencyKey, description, actor);
        if (refund == null || (sellerOrder != null && !sameSeller(seller, sellerOrder.getSeller())))
            throw new IllegalArgumentException("Refund ledger entry requires the matching seller.");
        this.refund = refund;
    }

    public Long getId() { return id; }
    public Seller getSeller() { return seller; }
    public SellerOrder getSellerOrder() { return sellerOrder; }
    public SellerPayout getPayout() { return payout; }
    public Refund getRefund() { return refund; }
    public SellerEarningsEntryType getEntryType() { return entryType; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getSourceEvent() { return sourceEvent; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getDescription() { return description; }
    public User getActor() { return actor; }
    public Instant getCreatedAt() { return createdAt; }

    private static boolean sameSeller(Seller first, Seller second) {
        if (first == second) return true;
        return first.getId() != null && first.getId().equals(second != null ? second.getId() : null);
    }
}
