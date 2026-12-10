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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * JPA entity representing a seller storefront on ShopSphere, including the seeded
 * default "ShopSphere Direct" house seller created during Phase 0 migration.
 */
@Entity
@BatchSize(size = 25)
@Table(
        name = "sellers",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_sellers_slug", columnNames = "slug"),
                @UniqueConstraint(name = "uk_sellers_user_id", columnNames = "user_id")
        },
        indexes = {
                @Index(name = "idx_sellers_approval_active", columnList = "approval_status, active"),
                @Index(name = "idx_sellers_house_seller", columnList = "house_seller"),
                @Index(name = "idx_sellers_reviewed_by_admin", columnList = "reviewed_by_admin_id")
        }
)
public class Seller {

    public static final String HOUSE_SELLER_SLUG = "shopsphere-direct";
    public static final String HOUSE_SELLER_NAME = "ShopSphere Direct";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @OneToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "user_id", nullable = true, foreignKey = @ForeignKey(name = "fk_sellers_user"))
    private User user;

    @NotBlank(message = "Shop name is required")
    @Size(max = 150, message = "Shop name must not exceed 150 characters")
    @Column(name = "shop_name", nullable = false, length = 150)
    private String shopName;

    @NotBlank(message = "Shop slug is required")
    @Size(max = 160, message = "Shop slug must not exceed 160 characters")
    @Column(name = "slug", nullable = false, length = 160)
    private String slug;

    @Size(max = 1000, message = "Description must not exceed 1000 characters")
    @Column(name = "description", length = 1000)
    private String description;

    @NotBlank(message = "City is required")
    @Size(max = 100, message = "City must not exceed 100 characters")
    @Column(name = "city", nullable = false, length = 100)
    private String city = "Coimbatore";

    @NotBlank(message = "State is required")
    @Size(max = 100, message = "State must not exceed 100 characters")
    @Column(name = "state", nullable = false, length = 100)
    private String state = "Tamil Nadu";

    @Size(max = 20, message = "Postal code must not exceed 20 characters")
    @Column(name = "postal_code", length = 20)
    private String postalCode;

    @Size(max = 120, message = "Owner name must not exceed 120 characters")
    @Column(name = "owner_name", length = 120)
    private String ownerName;

    @Size(max = 160, message = "Business name must not exceed 160 characters")
    @Column(name = "business_name", length = 160)
    private String businessName;

    @Enumerated(EnumType.STRING)
    @Column(name = "business_type", length = 32)
    private BusinessType businessType;

    @Size(max = 180, message = "Support email must not exceed 180 characters")
    @Column(name = "support_email", length = 180)
    private String supportEmail;

    @Size(max = 24, message = "Support phone must not exceed 24 characters")
    @Column(name = "support_phone", length = 24)
    private String supportPhone;

    @Size(max = 200, message = "Address line 1 must not exceed 200 characters")
    @Column(name = "address_line_1", length = 200)
    private String addressLine1;

    @Size(max = 200, message = "Address line 2 must not exceed 200 characters")
    @Column(name = "address_line_2", length = 200)
    private String addressLine2;

    @Size(max = 500, message = "Service cities must not exceed 500 characters")
    @Column(name = "service_cities", length = 500)
    private String serviceCities;

    @Size(max = 20, message = "PAN masked value must not exceed 20 characters")
    @Column(name = "pan_masked", length = 20)
    private String panMasked;

    @Size(max = 20, message = "GSTIN must not exceed 20 characters")
    @Column(name = "gstin", length = 20)
    private String gstin;

    @Size(max = 500, message = "Rejection reason must not exceed 500 characters")
    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Size(max = 500, message = "Suspension reason must not exceed 500 characters")
    @Column(name = "suspension_reason", length = 500)
    private String suspensionReason;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "reviewed_by_admin_id", nullable = true, foreignKey = @ForeignKey(name = "fk_sellers_reviewed_by_admin"))
    private User reviewedByAdmin;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "suspended_at")
    private Instant suspendedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 32)
    private SellerApprovalStatus approvalStatus = SellerApprovalStatus.PENDING_APPROVAL;

    @DecimalMin(value = "0.00", message = "Commission rate cannot be negative")
    @Digits(integer = 3, fraction = 2, message = "Commission rate must have at most 3 integer digits and 2 decimal places")
    @Column(name = "commission_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal commissionRate = BigDecimal.ZERO.setScale(2);

    @Column(name = "house_seller", nullable = false)
    private Boolean houseSeller = Boolean.FALSE;

    @Column(name = "active", nullable = false)
    private Boolean active = Boolean.TRUE;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Seller() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getShopName() {
        return shopName;
    }

    public void setShopName(String shopName) {
        this.shopName = shopName;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public String getPostalCode() {
        return postalCode;
    }

    public void setPostalCode(String postalCode) {
        this.postalCode = postalCode;
    }

    public SellerApprovalStatus getApprovalStatus() {
        return approvalStatus;
    }

    public void setApprovalStatus(SellerApprovalStatus approvalStatus) {
        this.approvalStatus = approvalStatus;
    }

    public BigDecimal getCommissionRate() {
        return commissionRate;
    }

    public void setCommissionRate(BigDecimal commissionRate) {
        this.commissionRate = commissionRate;
    }

    public Boolean getHouseSeller() {
        return houseSeller;
    }

    public void setHouseSeller(Boolean houseSeller) {
        this.houseSeller = houseSeller;
    }

    public Boolean getActive() {
        return active;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public void setApprovedAt(Instant approvedAt) {
        this.approvedAt = approvedAt;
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

    public String getOwnerName() {
        return ownerName;
    }

    public void setOwnerName(String ownerName) {
        this.ownerName = ownerName;
    }

    public String getBusinessName() {
        return businessName;
    }

    public void setBusinessName(String businessName) {
        this.businessName = businessName;
    }

    public BusinessType getBusinessType() {
        return businessType;
    }

    public void setBusinessType(BusinessType businessType) {
        this.businessType = businessType;
    }

    public String getSupportEmail() {
        return supportEmail;
    }

    public void setSupportEmail(String supportEmail) {
        this.supportEmail = supportEmail;
    }

    public String getSupportPhone() {
        return supportPhone;
    }

    public void setSupportPhone(String supportPhone) {
        this.supportPhone = supportPhone;
    }

    public String getAddressLine1() {
        return addressLine1;
    }

    public void setAddressLine1(String addressLine1) {
        this.addressLine1 = addressLine1;
    }

    public String getAddressLine2() {
        return addressLine2;
    }

    public void setAddressLine2(String addressLine2) {
        this.addressLine2 = addressLine2;
    }

    public String getServiceCities() {
        return serviceCities;
    }

    public void setServiceCities(String serviceCities) {
        this.serviceCities = serviceCities;
    }

    public String getPanMasked() {
        return panMasked;
    }

    public void setPanMasked(String panMasked) {
        this.panMasked = panMasked;
    }

    public String getGstin() {
        return gstin;
    }

    public void setGstin(String gstin) {
        this.gstin = gstin;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public void setRejectionReason(String rejectionReason) {
        this.rejectionReason = rejectionReason;
    }

    public String getSuspensionReason() {
        return suspensionReason;
    }

    public void setSuspensionReason(String suspensionReason) {
        this.suspensionReason = suspensionReason;
    }

    public User getReviewedByAdmin() {
        return reviewedByAdmin;
    }

    public void setReviewedByAdmin(User reviewedByAdmin) {
        this.reviewedByAdmin = reviewedByAdmin;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(Instant reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public Instant getSuspendedAt() {
        return suspendedAt;
    }

    public void setSuspendedAt(Instant suspendedAt) {
        this.suspendedAt = suspendedAt;
    }

    public boolean isOperational() {
        return approvalStatus == SellerApprovalStatus.APPROVED
                && Boolean.TRUE.equals(active)
                && (user == null || Boolean.TRUE.equals(user.getActive()));
    }
}
