package com.ecommerce.controller;

import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.ProductReviewResponse;
import com.ecommerce.dto.ReviewModerationRequest;
import com.ecommerce.entity.ProductReviewStatus;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.ProductReviewService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/reviews")
@PreAuthorize("hasRole('ADMIN')")
public class AdminReviewController {

    private final ProductReviewService reviews;

    public AdminReviewController(ProductReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping
    public PagedResponse<ProductReviewResponse> list(
            @RequestParam(required = false) ProductReviewStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return reviews.adminReviews(status, page, size);
    }

    @PostMapping("/{reviewId}/approve")
    public ProductReviewResponse approve(
            @PathVariable Long reviewId,
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return reviews.approve(reviewId, principal.getUserId());
    }

    @PostMapping("/{reviewId}/reject")
    public ProductReviewResponse reject(
            @PathVariable Long reviewId,
            @Valid @RequestBody ReviewModerationRequest request,
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return reviews.reject(reviewId, principal.getUserId(), request);
    }
}
