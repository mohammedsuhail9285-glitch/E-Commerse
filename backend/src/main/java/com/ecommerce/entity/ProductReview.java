package com.ecommerce.entity;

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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(
        name = "product_reviews",
        uniqueConstraints = @UniqueConstraint(name = "uk_product_reviews_order_item", columnNames = "order_item_id"),
        indexes = {
                @Index(name = "idx_product_reviews_product_status_created", columnList = "product_id, status, created_at"),
                @Index(name = "idx_product_reviews_seller_status_created", columnList = "seller_id, status, created_at"),
                @Index(name = "idx_product_reviews_customer_updated", columnList = "customer_user_id, updated_at")
        }
)
public class ProductReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, foreignKey = @ForeignKey(name = "fk_product_reviews_product"))
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seller_id", nullable = false, foreignKey = @ForeignKey(name = "fk_product_reviews_seller"))
    private Seller seller;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_product_reviews_customer"))
    private User customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_item_id", nullable = false, unique = true,
            foreignKey = @ForeignKey(name = "fk_product_reviews_order_item"))
    private OrderItem orderItem;

    @Min(1)
    @Max(5)
    @Column(nullable = false)
    private Integer rating;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 2000)
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private ProductReviewStatus status = ProductReviewStatus.PENDING;

    @Column(name = "moderation_note", length = 500)
    private String moderationNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "moderated_by_user_id", foreignKey = @ForeignKey(name = "fk_product_reviews_moderator"))
    private User moderatedBy;

    @Column(name = "moderated_at")
    private Instant moderatedAt;

    @Column(nullable = false)
    private Integer revision = 1;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    protected ProductReview() {
    }

    public ProductReview(Product product, Seller seller, User customer, OrderItem orderItem,
            Integer rating, String title, String body) {
        this.product = product;
        this.seller = seller;
        this.customer = customer;
        this.orderItem = orderItem;
        this.rating = rating;
        this.title = title;
        this.body = body;
    }

    public void edit(Integer nextRating, String nextTitle, String nextBody) {
        if (status == ProductReviewStatus.DELETED || status == ProductReviewStatus.REMOVED) {
            throw new IllegalStateException("This review can no longer be edited.");
        }
        rating = nextRating;
        title = nextTitle;
        body = nextBody;
        status = ProductReviewStatus.PENDING;
        moderationNote = null;
        moderatedBy = null;
        moderatedAt = null;
        revision++;
    }

    public void deleteByCustomer() {
        if (status == ProductReviewStatus.DELETED || status == ProductReviewStatus.REMOVED) {
            throw new IllegalStateException("This review is already unavailable.");
        }
        status = ProductReviewStatus.DELETED;
        revision++;
    }

    public void moderate(User admin, ProductReviewStatus nextStatus, String note, Instant now) {
        if (status != ProductReviewStatus.PENDING) {
            throw new IllegalStateException("Only pending reviews can be moderated.");
        }
        if (nextStatus != ProductReviewStatus.APPROVED && nextStatus != ProductReviewStatus.REJECTED) {
            throw new IllegalArgumentException("Review moderation must approve or reject the review.");
        }
        if (nextStatus == ProductReviewStatus.REJECTED && (note == null || note.isBlank())) {
            throw new IllegalArgumentException("A moderation reason is required when rejecting a review.");
        }
        status = nextStatus;
        moderationNote = note;
        moderatedBy = admin;
        moderatedAt = now;
        revision++;
    }

    public Long getId() { return id; }
    public Product getProduct() { return product; }
    public Seller getSeller() { return seller; }
    public User getCustomer() { return customer; }
    public OrderItem getOrderItem() { return orderItem; }
    public Integer getRating() { return rating; }
    public String getTitle() { return title; }
    public String getBody() { return body; }
    public ProductReviewStatus getStatus() { return status; }
    public String getModerationNote() { return moderationNote; }
    public User getModeratedBy() { return moderatedBy; }
    public Instant getModeratedAt() { return moderatedAt; }
    public Integer getRevision() { return revision; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
