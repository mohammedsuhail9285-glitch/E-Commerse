package com.ecommerce.controller;

import com.ecommerce.dto.AdminSellerSummaryResponse;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.SellerAdminPayloads.SellerApproveRequest;
import com.ecommerce.dto.SellerAdminPayloads.SellerCommissionRequest;
import com.ecommerce.dto.SellerAdminPayloads.SellerModerationReasonRequest;
import com.ecommerce.dto.SellerKycDocumentResponse;
import com.ecommerce.dto.SellerProfileResponse;
import com.ecommerce.dto.VerifyKycDocumentRequest;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.AdminSellerService;
import com.ecommerce.service.SellerKycService;
import jakarta.validation.Valid;
import java.math.BigDecimal;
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
 * Admin-only REST endpoints for marketplace seller verification, KYC review,
 * activation/suspension lifecycle control, and commission rate configuration.
 */
@RestController
@RequestMapping("/api/admin/sellers")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSellerController {

    private final AdminSellerService adminSellerService;
    private final SellerKycService sellerKycService;

    public AdminSellerController(
            AdminSellerService adminSellerService,
            SellerKycService sellerKycService
    ) {
        this.adminSellerService = adminSellerService;
        this.sellerKycService = sellerKycService;
    }

    @GetMapping
    public ResponseEntity<PagedResponse<AdminSellerSummaryResponse>> listSellers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) SellerApprovalStatus status,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(adminSellerService.getSellers(search, status, active, sortDir, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SellerProfileResponse> getSellerDetails(@PathVariable Long id) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(adminSellerService.getSellerDetails(id));
    }

    @PatchMapping("/{id}/approve")
    public ResponseEntity<SellerProfileResponse> approveSeller(
            @PathVariable Long id,
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @Valid @RequestBody(required = false) SellerApproveRequest request
    ) {
        BigDecimal rate = request != null ? request.commissionRate() : null;
        return ResponseEntity.ok(adminSellerService.approveSeller(id, principalEmail(principal), rate));
    }

    @PatchMapping("/{id}/reject")
    public ResponseEntity<SellerProfileResponse> rejectSeller(
            @PathVariable Long id,
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @Valid @RequestBody SellerModerationReasonRequest request
    ) {
        return ResponseEntity.ok(adminSellerService.rejectSeller(id, principalEmail(principal), request.reason()));
    }

    @PatchMapping("/{id}/suspend")
    public ResponseEntity<SellerProfileResponse> suspendSeller(
            @PathVariable Long id,
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @Valid @RequestBody SellerModerationReasonRequest request
    ) {
        return ResponseEntity.ok(adminSellerService.suspendSeller(id, principalEmail(principal), request.reason()));
    }

    @PatchMapping("/{id}/activate")
    public ResponseEntity<SellerProfileResponse> activateSeller(
            @PathVariable Long id,
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return ResponseEntity.ok(adminSellerService.activateSeller(id, principalEmail(principal)));
    }

    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<SellerProfileResponse> deactivateSeller(
            @PathVariable Long id,
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return ResponseEntity.ok(adminSellerService.deactivateSeller(id, principalEmail(principal)));
    }

    @PatchMapping("/{id}/commission")
    public ResponseEntity<SellerProfileResponse> updateCommissionRate(
            @PathVariable Long id,
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @Valid @RequestBody SellerCommissionRequest request
    ) {
        return ResponseEntity.ok(
                adminSellerService.updateCommissionRate(id, principalEmail(principal), request.commissionRate())
        );
    }

    @PatchMapping("/{id}/kyc/{docId}")
    public ResponseEntity<SellerKycDocumentResponse> verifyKycDocument(
            @PathVariable Long id,
            @PathVariable Long docId,
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @Valid @RequestBody VerifyKycDocumentRequest request
    ) {
        return ResponseEntity.ok(
                adminSellerService.verifyKycDocument(id, docId, principalEmail(principal), request)
        );
    }

    @GetMapping("/{id}/kyc/{docId}/view")
    public ResponseEntity<byte[]> viewKycDocument(
            @PathVariable Long id,
            @PathVariable Long docId
    ) {
        return SellerController.buildPrivateDocumentResponse(
                sellerKycService.downloadDocumentForAdmin(id, docId)
        );
    }

    private static String principalEmail(ShopSphereUserDetails principal) {
        return principal != null ? principal.getUsername() : null;
    }
}
