package com.ecommerce.controller;

import com.ecommerce.dto.CreateProductReviewRequest;
import com.ecommerce.dto.EligibleReviewPurchaseResponse;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.ProductReviewResponse;
import com.ecommerce.dto.UpdateProductReviewRequest;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.ProductReviewService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ProductReviewController {

    private final ProductReviewService reviews;

    public ProductReviewController(ProductReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping("/products/{productId}/reviews")
    public ResponseEntity<PagedResponse<ProductReviewResponse>> publicReviews(
            @PathVariable Long productId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(reviews.publicReviews(productId, page, size));
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    @GetMapping("/reviews/eligible")
    public List<EligibleReviewPurchaseResponse> eligiblePurchases(
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return reviews.eligiblePurchases(principal.getUserId());
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    @GetMapping("/reviews/mine")
    public PagedResponse<ProductReviewResponse> myReviews(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return reviews.myReviews(principal.getUserId(), page, size);
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    @PostMapping("/reviews")
    public ResponseEntity<ProductReviewResponse> create(
            @Valid @RequestBody CreateProductReviewRequest request,
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(reviews.create(principal.getUserId(), request));
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    @PutMapping("/reviews/{reviewId}")
    public ProductReviewResponse update(
            @PathVariable Long reviewId,
            @Valid @RequestBody UpdateProductReviewRequest request,
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return reviews.update(reviewId, principal.getUserId(), request);
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    @DeleteMapping("/reviews/{reviewId}")
    public ResponseEntity<Void> delete(
            @PathVariable Long reviewId,
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        reviews.delete(reviewId, principal.getUserId());
        return ResponseEntity.noContent().build();
    }
}
