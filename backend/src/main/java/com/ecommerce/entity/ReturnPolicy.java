package com.ecommerce.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "return_policies")
public class ReturnPolicy {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private ReturnPolicyScope scope;
    @Column(name = "scope_key", nullable = false, unique = true, length = 160) private String scopeKey;
    @Column(length = 80) private String category;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "product_id") private Product product;
    @Column(nullable = false) private boolean eligible = true;
    @Column(name = "change_of_mind_allowed", nullable = false) private boolean changeOfMindAllowed = true;
    @Column(name = "condition_requirements", nullable = false, length = 1000) private String conditionRequirements;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "updated_by_user_id", nullable = false) private User updatedBy;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    protected ReturnPolicy() {}
    public ReturnPolicy(ReturnPolicyScope scope, String category, Product product, boolean eligible,
            boolean changeOfMindAllowed, String conditionRequirements, User actor, Instant now) {
        this.scope=scope; this.scopeKey=scope == ReturnPolicyScope.GLOBAL ? "GLOBAL" : scope == ReturnPolicyScope.CATEGORY ? "CATEGORY:" + category.toLowerCase(java.util.Locale.ROOT) : "PRODUCT:" + product.getId(); this.category=category; this.product=product; this.eligible=eligible;
        this.changeOfMindAllowed=changeOfMindAllowed; this.conditionRequirements=conditionRequirements;
        this.updatedBy=actor; this.updatedAt=now;
    }
    public void update(boolean eligible, boolean changeOfMindAllowed, String conditionRequirements, User actor, Instant now) {
        if(conditionRequirements==null||conditionRequirements.isBlank()) throw new IllegalArgumentException("Product condition requirements are required.");
        this.eligible=eligible; this.changeOfMindAllowed=changeOfMindAllowed;
        this.conditionRequirements=conditionRequirements.trim(); this.updatedBy=actor; this.updatedAt=now;
    }
    public Long getId() { return id; }
    public ReturnPolicyScope getScope() { return scope; }
    public String getScopeKey() { return scopeKey; }
    public String getCategory() { return category; }
    public Product getProduct() { return product; }
    public boolean isEligible() { return eligible; }
    public boolean isChangeOfMindAllowed() { return changeOfMindAllowed; }
    public String getConditionRequirements() { return conditionRequirements; }
    public Instant getUpdatedAt() { return updatedAt; }
}
