package com.ecommerce.controller;

import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.SellerFinanceSummaryResponse;
import com.ecommerce.dto.SellerLedgerEntryResponse;
import com.ecommerce.dto.SellerPayoutResponse;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.SellerFinancialService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/seller")
@PreAuthorize("hasRole('SELLER')")
public class SellerFinanceController {
    private final SellerFinancialService financialService;
    public SellerFinanceController(SellerFinancialService financialService) { this.financialService = financialService; }

    @GetMapping("/finance/summary")
    public ResponseEntity<SellerFinanceSummaryResponse> summary(@AuthenticationPrincipal ShopSphereUserDetails principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(financialService.getSellerFinanceSummary(requireUserId(principal)));
    }

    @GetMapping("/finance/ledger")
    public ResponseEntity<PagedResponse<SellerLedgerEntryResponse>> ledger(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(financialService.getSellerLedger(requireUserId(principal), page, size));
    }

    @GetMapping("/finance/ledger/{id}")
    public ResponseEntity<SellerLedgerEntryResponse> ledgerEntry(
            @AuthenticationPrincipal ShopSphereUserDetails principal, @PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(financialService.getSellerLedgerEntry(requireUserId(principal), id));
    }

    @GetMapping("/payouts")
    public ResponseEntity<PagedResponse<SellerPayoutResponse>> payouts(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(financialService.getSellerPayouts(requireUserId(principal), page, size));
    }

    @GetMapping("/payouts/{id}")
    public ResponseEntity<SellerPayoutResponse> payout(
            @AuthenticationPrincipal ShopSphereUserDetails principal, @PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(financialService.getSellerPayout(requireUserId(principal), id));
    }

    private static Long requireUserId(ShopSphereUserDetails principal) {
        if (principal == null) throw new InsufficientAuthenticationException("Authentication is required.");
        return principal.getUserId();
    }
}
