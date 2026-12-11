package com.ecommerce.controller;

import com.ecommerce.dto.AdminFinanceSummaryResponse;
import com.ecommerce.dto.CreateSellerPayoutRequest;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.PaymentReviewResolutionResponse;
import com.ecommerce.dto.RecordSellerPayoutPaymentRequest;
import com.ecommerce.dto.RejectSellerPayoutRequest;
import com.ecommerce.dto.ResolvePaymentReviewRequest;
import com.ecommerce.dto.SellerPayoutResponse;
import com.ecommerce.entity.SellerPayoutStatus;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.SellerFinancialService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminFinanceController {
    private final SellerFinancialService financialService;
    public AdminFinanceController(SellerFinancialService financialService) { this.financialService = financialService; }

    @GetMapping("/finance/summary")
    public ResponseEntity<AdminFinanceSummaryResponse> summary(@AuthenticationPrincipal ShopSphereUserDetails principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(financialService.getAdminFinanceSummary(requireUserId(principal)));
    }

    @GetMapping("/payouts")
    public ResponseEntity<PagedResponse<SellerPayoutResponse>> payouts(
            @RequestParam(required = false) Long sellerId,
            @RequestParam(required = false) SellerPayoutStatus status,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(financialService.getAdminPayouts(sellerId, status, from, to, page, size));
    }

    @GetMapping("/payouts/{id}")
    public ResponseEntity<SellerPayoutResponse> payout(@PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(financialService.getAdminPayout(id));
    }

    @PostMapping("/payouts")
    public ResponseEntity<SellerPayoutResponse> create(@Valid @RequestBody CreateSellerPayoutRequest request,
            @AuthenticationPrincipal ShopSphereUserDetails principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(financialService.createPayout(request, requireUserId(principal)));
    }

    @PostMapping("/payouts/{id}/approve")
    public ResponseEntity<SellerPayoutResponse> approve(@PathVariable Long id,
            @AuthenticationPrincipal ShopSphereUserDetails principal) {
        return ResponseEntity.ok(financialService.approvePayoutResponse(id, requireUserId(principal)));
    }

    @PostMapping("/payouts/{id}/reject")
    public ResponseEntity<SellerPayoutResponse> reject(@PathVariable Long id,
            @Valid @RequestBody RejectSellerPayoutRequest request,
            @AuthenticationPrincipal ShopSphereUserDetails principal) {
        return ResponseEntity.ok(financialService.rejectPayout(id, request, requireUserId(principal)));
    }

    @PostMapping("/payouts/{id}/record-payment")
    public ResponseEntity<SellerPayoutResponse> recordPayment(@PathVariable Long id,
            @Valid @RequestBody RecordSellerPayoutPaymentRequest request,
            @AuthenticationPrincipal ShopSphereUserDetails principal) {
        return ResponseEntity.ok(financialService.recordPayment(id, request, requireUserId(principal)));
    }

    @PostMapping("/finance/payments/{paymentId}/resolve-review")
    public ResponseEntity<PaymentReviewResolutionResponse> resolveReview(@PathVariable Long paymentId,
            @Valid @RequestBody ResolvePaymentReviewRequest request,
            @AuthenticationPrincipal ShopSphereUserDetails principal) {
        return ResponseEntity.ok(financialService.resolvePaymentReview(paymentId, request.note(), requireUserId(principal)));
    }

    private static Long requireUserId(ShopSphereUserDetails principal) {
        if (principal == null) throw new InsufficientAuthenticationException("Administrator authentication is required.");
        return principal.getUserId();
    }
}
