package com.ecommerce.controller;

import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.ProductReviewResponse;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.ProductReviewService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/seller/reviews")
@PreAuthorize("hasRole('SELLER')")
public class SellerReviewController {

    private final ProductReviewService reviews;

    public SellerReviewController(ProductReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping
    public PagedResponse<ProductReviewResponse> list(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return reviews.sellerReviews(principal.getUserId(), page, size);
    }
}
