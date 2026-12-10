package com.ecommerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Immutable audit record of a COD amount collected for one seller shipment.
 */
@Entity
@Table(
        name = "cod_collections",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_cod_collections_seller_order",
                columnNames = "seller_order_id"
        ),
        indexes = @Index(name = "idx_cod_collections_collected_by", columnList = "collected_by_user_id")
)
public class CodCollection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "seller_order_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_cod_collections_seller_order")
    )
    private SellerOrder sellerOrder;

    @Column(name = "amount", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "collected_at", nullable = false, updatable = false)
    private Instant collectedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "collected_by_user_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_cod_collections_collected_by_user")
    )
    private User collectedBy;

    protected CodCollection() {
    }

    public CodCollection(SellerOrder sellerOrder, BigDecimal amount, Instant collectedAt, User collectedBy) {
        this.sellerOrder = sellerOrder;
        this.amount = amount;
        this.collectedAt = collectedAt;
        this.collectedBy = collectedBy;
    }

    public Long getId() {
        return id;
    }

    public SellerOrder getSellerOrder() {
        return sellerOrder;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Instant getCollectedAt() {
        return collectedAt;
    }

    public User getCollectedBy() {
        return collectedBy;
    }
}
