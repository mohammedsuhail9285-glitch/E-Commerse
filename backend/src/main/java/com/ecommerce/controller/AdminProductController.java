package com.ecommerce.controller;

import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.ProductModerationPayloads.ProductApproveRequest;
import com.ecommerce.dto.ProductModerationPayloads.ProductRejectRequest;
import com.ecommerce.dto.SellerProductResponse;
import com.ecommerce.entity.ProductApprovalStatus;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.AdminProductModerationService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin-only REST endpoints for listing marketplace products with seller/moderation metadata
 * and approving or rejecting seller product listings.
 */
@RestController
@RequestMapping("/api/admin/products")
@PreAuthorize("hasRole('ADMIN')")
public class AdminProductController {

    private final AdminProductModerationService adminProductModerationService;

    public AdminProductController(AdminProductModerationService adminProductModerationService) {
        this.adminProductModerationService = adminProductModerationService;
    }

    @GetMapping
    public ResponseEntity<PagedResponse<SellerProductResponse>> listProductsForModeration(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long sellerId,
            @RequestParam(required = false) ProductApprovalStatus approvalStatus,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "updatedAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(adminProductModerationService.getAdminProducts(
                        search,
                        category,
                        sellerId,
                        approvalStatus,
                        active,
                        sortBy,
                        sortDir,
                        page,
                        size
                ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SellerProductResponse> getProductDetails(@PathVariable Long id) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(adminProductModerationService.getAdminProductById(id));
    }

    @PatchMapping("/{id}/approve")
    public ResponseEntity<SellerProductResponse> approveProduct(
            @PathVariable Long id,
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @Valid @RequestBody(required = false) ProductApproveRequest request
    ) {
        return ResponseEntity.ok(
                adminProductModerationService.approveProduct(id, principalEmail(principal))
        );
    }

    @PatchMapping("/{id}/reject")
    public ResponseEntity<SellerProductResponse> rejectProduct(
            @PathVariable Long id,
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @Valid @RequestBody ProductRejectRequest request
    ) {
        return ResponseEntity.ok(
                adminProductModerationService.rejectProduct(id, principalEmail(principal), request.reason())
        );
    }

    private static String principalEmail(ShopSphereUserDetails principal) {
        return principal != null ? principal.getUsername() : null;
    }
}
