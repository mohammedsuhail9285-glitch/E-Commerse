package com.ecommerce.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.CascadeType;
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
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * JPA entity representing a sellable product in the e-commerce catalogue.
 */
@Entity
@Table(
        name = "products",
        indexes = {
                @Index(name = "idx_products_sku", columnList = "sku", unique = true),
                @Index(name = "idx_products_category", columnList = "category"),
                @Index(name = "idx_products_active", columnList = "active"),
                @Index(name = "idx_products_active_created", columnList = "active, created_at"),
                @Index(name = "idx_products_name", columnList = "name"),
                @Index(name = "idx_products_price", columnList = "price"),
                @Index(name = "idx_products_seller_id", columnList = "seller_id"),
                @Index(name = "idx_products_seller_active", columnList = "seller_id, active"),
                @Index(name = "idx_products_approval_active", columnList = "approval_status, active"),
                @Index(name = "idx_products_seller_approval_active", columnList = "seller_id, approval_status, active"),
                @Index(name = "idx_products_moderated_by_admin", columnList = "moderated_by_admin_id")
        }
)
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seller_id", nullable = false, foreignKey = @ForeignKey(name = "fk_products_seller"))
    private Seller seller;

    @NotBlank(message = "Product name is required")
    @Size(max = 150, message = "Product name must not exceed 150 characters")
    @Column(nullable = false, length = 150)
    private String name;

    @NotBlank(message = "Product description is required")
    @Size(max = 2000, message = "Description must not exceed 2000 characters")
    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @NotNull(message = "Price is required")
    @DecimalMin(value = "0.01", message = "Price must be greater than zero")
    @Digits(integer = 10, fraction = 2, message = "Price must have at most 10 integer digits and 2 decimal places")
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @NotBlank(message = "Category is required")
    @Size(max = 80, message = "Category must not exceed 80 characters")
    @Column(nullable = false, length = 80)
    private String category;

    @NotBlank(message = "Brand is required")
    @Size(max = 80, message = "Brand must not exceed 80 characters")
    @Column(nullable = false, length = 80)
    private String brand;

    @NotBlank(message = "SKU is required")
    @Size(max = 64, message = "SKU must not exceed 64 characters")
    @Column(nullable = false, unique = true, length = 64)
    private String sku;

    @Size(max = 1000, message = "Image URL must not exceed 1000 characters")
    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    @NotNull(message = "Stock quantity is required")
    @Min(value = 0, message = "Stock quantity cannot be negative")
    @Column(name = "stock_quantity", nullable = false)
    private Integer stockQuantity;

    @Column(nullable = false)
    private Boolean active = Boolean.TRUE;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 32)
    private ProductApprovalStatus approvalStatus = ProductApprovalStatus.APPROVED;

    @Size(max = 500, message = "Moderation reason must not exceed 500 characters")
    @Column(name = "moderation_reason", length = 500)
    private String moderationReason;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "moderated_by_admin_id", nullable = true, foreignKey = @ForeignKey(name = "fk_products_moderated_by_admin"))
    private User moderatedByAdmin;

    @Column(name = "moderated_at")
    private Instant moderatedAt;

    @Column(name = "submitted_for_review_at")
    private Instant submittedForReviewAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @BatchSize(size = 25)
    @OrderBy("displayOrder ASC, id ASC")
    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProductImage> images = new ArrayList<>();

    public Product() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Seller getSeller() {
        return seller;
    }

    public void setSeller(Seller seller) {
        this.seller = seller;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public String getSku() {
        return sku;
    }

    public void setSku(String sku) {
        this.sku = sku;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public Integer getStockQuantity() {
        return stockQuantity;
    }

    public void setStockQuantity(Integer stockQuantity) {
        this.stockQuantity = stockQuantity;
    }

    public Boolean getActive() {
        return active;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }

    public ProductApprovalStatus getApprovalStatus() {
        return approvalStatus;
    }

    public void setApprovalStatus(ProductApprovalStatus approvalStatus) {
        this.approvalStatus = approvalStatus;
    }

    public String getModerationReason() {
        return moderationReason;
    }

    public void setModerationReason(String moderationReason) {
        this.moderationReason = moderationReason;
    }

    public User getModeratedByAdmin() {
        return moderatedByAdmin;
    }

    public void setModeratedByAdmin(User moderatedByAdmin) {
        this.moderatedByAdmin = moderatedByAdmin;
    }

    public Instant getModeratedAt() {
        return moderatedAt;
    }

    public void setModeratedAt(Instant moderatedAt) {
        this.moderatedAt = moderatedAt;
    }

    public Instant getSubmittedForReviewAt() {
        return submittedForReviewAt;
    }

    public void setSubmittedForReviewAt(Instant submittedForReviewAt) {
        this.submittedForReviewAt = submittedForReviewAt;
    }

    public boolean isStorefrontVisible() {
        return Boolean.TRUE.equals(active)
                && approvalStatus == ProductApprovalStatus.APPROVED
                && seller != null
                && seller.isOperational();
    }

    /**
     * Marks a product for admin moderation review while clearing prior review outcome fields.
     */
    public void markPendingReview(Instant submittedAt) {
        this.approvalStatus = ProductApprovalStatus.PENDING_REVIEW;
        this.moderationReason = null;
        this.moderatedByAdmin = null;
        this.moderatedAt = null;
        this.submittedForReviewAt = submittedAt != null ? submittedAt : Instant.now();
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

    public List<ProductImage> getImages() {
        return images;
    }

    public void replaceImages(List<ProductImage> gallery) {
        this.images.clear();
        if (gallery != null) {
            for (ProductImage image : gallery) {
                image.setProduct(this);
                this.images.add(image);
            }
        }
        syncPrimaryImageUrl();
    }

    public void syncPrimaryImageUrl() {
        if (this.images == null || this.images.isEmpty()) {
            this.imageUrl = null;
            return;
        }
        ProductImage primary = this.images.stream()
                .filter(img -> Boolean.TRUE.equals(img.getPrimaryImage()))
                .findFirst()
                .orElse(this.images.get(0));
        for (ProductImage img : this.images) {
            img.setPrimaryImage(img == primary);
        }
        this.imageUrl = primary.getImageUrl();
    }
}
