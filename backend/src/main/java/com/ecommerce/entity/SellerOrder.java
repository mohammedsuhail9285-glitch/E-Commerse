package com.ecommerce.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.OneToOne;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Seller-specific child shipment/sub-order generated when a customer order is split by vendor.
 * Snapshots seller identity and commission figures at checkout without mutating the parent payment record.
 */
@Entity
@BatchSize(size = 25)
@Table(
        name = "seller_orders",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_seller_orders_sub_order_number", columnNames = "sub_order_number"),
                @UniqueConstraint(name = "uk_seller_orders_parent_seller", columnNames = {"parent_order_id", "seller_id"})
        },
        indexes = {
                @Index(name = "idx_seller_orders_parent_order_id", columnList = "parent_order_id"),
                @Index(name = "idx_seller_orders_seller_created", columnList = "seller_id, created_at"),
                @Index(name = "idx_seller_orders_seller_status", columnList = "seller_id, status")
        }
)
public class SellerOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "parent_order_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_seller_orders_parent_order")
    )
    private Order parentOrder;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "seller_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_seller_orders_seller")
    )
    private Seller seller;

    @Column(name = "sub_order_number", nullable = false, length = 40)
    private String subOrderNumber;

    @Column(name = "seller_name_snapshot", nullable = false, length = 150)
    private String sellerNameSnapshot;

    @Column(name = "seller_slug_snapshot", length = 160)
    private String sellerSlugSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private OrderStatus status = OrderStatus.PLACED;

    @Column(name = "total_units", nullable = false)
    private Integer totalUnits;

    @Column(name = "subtotal_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotalAmount;

    @Column(name = "commission_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal commissionRate = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    @Column(name = "commission_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal commissionAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    @Column(name = "net_seller_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal netSellerAmount;

    @Column(name = "tracking_number", length = 100)
    private String trackingNumber;

    @Column(name = "carrier_name", length = 80)
    private String carrierName;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "shipped_at")
    private Instant shippedAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @BatchSize(size = 25)
    @OneToMany(mappedBy = "sellerOrder")
    @OrderBy("id ASC")
    private List<OrderItem> items = new ArrayList<>();

    @OneToOne(mappedBy = "sellerOrder", fetch = FetchType.LAZY)
    private CodCollection codCollection;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public SellerOrder() {
    }

    public void addItem(OrderItem item) {
        items.add(item);
        item.setSellerOrder(this);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Order getParentOrder() {
        return parentOrder;
    }

    public void setParentOrder(Order parentOrder) {
        this.parentOrder = parentOrder;
    }

    public Seller getSeller() {
        return seller;
    }

    public void setSeller(Seller seller) {
        this.seller = seller;
    }

    public String getSubOrderNumber() {
        return subOrderNumber;
    }

    public void setSubOrderNumber(String subOrderNumber) {
        this.subOrderNumber = subOrderNumber;
    }

    public String getSellerNameSnapshot() {
        return sellerNameSnapshot;
    }

    public void setSellerNameSnapshot(String sellerNameSnapshot) {
        this.sellerNameSnapshot = sellerNameSnapshot;
    }

    public String getSellerSlugSnapshot() {
        return sellerSlugSnapshot;
    }

    public void setSellerSlugSnapshot(String sellerSlugSnapshot) {
        this.sellerSlugSnapshot = sellerSlugSnapshot;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public void setStatus(OrderStatus status) {
        this.status = status;
    }

    public Integer getTotalUnits() {
        return totalUnits;
    }

    public void setTotalUnits(Integer totalUnits) {
        this.totalUnits = totalUnits;
    }

    public BigDecimal getSubtotalAmount() {
        return subtotalAmount;
    }

    public void setSubtotalAmount(BigDecimal subtotalAmount) {
        this.subtotalAmount = subtotalAmount;
    }

    public BigDecimal getCommissionRate() {
        return commissionRate;
    }

    public void setCommissionRate(BigDecimal commissionRate) {
        this.commissionRate = commissionRate;
    }

    public BigDecimal getCommissionAmount() {
        return commissionAmount;
    }

    public void setCommissionAmount(BigDecimal commissionAmount) {
        this.commissionAmount = commissionAmount;
    }

    public BigDecimal getNetSellerAmount() {
        return netSellerAmount;
    }

    public void setNetSellerAmount(BigDecimal netSellerAmount) {
        this.netSellerAmount = netSellerAmount;
    }

    public String getTrackingNumber() {
        return trackingNumber;
    }

    public void setTrackingNumber(String trackingNumber) {
        this.trackingNumber = trackingNumber;
    }

    public String getCarrierName() {
        return carrierName;
    }

    public void setCarrierName(String carrierName) {
        this.carrierName = carrierName;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public void setCancellationReason(String cancellationReason) {
        this.cancellationReason = cancellationReason;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public void setConfirmedAt(Instant confirmedAt) {
        this.confirmedAt = confirmedAt;
    }

    public Instant getShippedAt() {
        return shippedAt;
    }

    public void setShippedAt(Instant shippedAt) {
        this.shippedAt = shippedAt;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }

    public void setDeliveredAt(Instant deliveredAt) {
        this.deliveredAt = deliveredAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public void setCancelledAt(Instant cancelledAt) {
        this.cancelledAt = cancelledAt;
    }

    public List<OrderItem> getItems() {
        return items;
    }

    public CodCollection getCodCollection() {
        return codCollection;
    }

    public void setCodCollection(CodCollection codCollection) {
        this.codCollection = codCollection;
    }

    public void setItems(List<OrderItem> items) {
        this.items = items;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
