package com.ecommerce.controller;

import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.SellerOrderPayloads.SellerOrderDashboardStatsResponse;
import com.ecommerce.dto.SellerOrderPayloads.SellerOrderDetailResponse;
import com.ecommerce.dto.SellerOrderPayloads.SellerOrderSummaryResponse;
import com.ecommerce.dto.UpdateOrderStatusRequest;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.SellerOrderService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Seller-only REST APIs for order metrics, listing, detail inspection, and shipment fulfilment
 * scoped strictly to the authenticated seller's storefront.
 */
@RestController
@RequestMapping("/api/seller/orders")
@PreAuthorize("hasRole('SELLER')")
public class SellerOrderController {

    private final SellerOrderService sellerOrderService;

    public SellerOrderController(SellerOrderService sellerOrderService) {
        this.sellerOrderService = sellerOrderService;
    }

    @GetMapping("/stats")
    public ResponseEntity<SellerOrderDashboardStatsResponse> getOrderStats(
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(sellerOrderService.getSellerOrderDashboardStats(requireUserId(principal)));
    }

    @GetMapping
    public ResponseEntity<PagedResponse<SellerOrderSummaryResponse>> listSellerOrders(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) PaymentMethod paymentMethod,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(sellerOrderService.getSellerOrders(
                        requireUserId(principal),
                        search,
                        status,
                        paymentMethod,
                        paymentStatus,
                        sortDir,
                        page,
                        size
                ));
    }

    @GetMapping("/{subOrderNumber}")
    public ResponseEntity<SellerOrderDetailResponse> getSellerOrderDetails(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @PathVariable String subOrderNumber
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(sellerOrderService.getSellerOrderDetails(requireUserId(principal), subOrderNumber));
    }

    @PatchMapping("/{subOrderNumber}/status")
    public ResponseEntity<SellerOrderDetailResponse> updateSellerOrderStatus(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @PathVariable String subOrderNumber,
            @Valid @RequestBody UpdateOrderStatusRequest request
    ) {
        return ResponseEntity.ok(
                sellerOrderService.updateSellerOrderStatus(requireUserId(principal), subOrderNumber, request)
        );
    }

    private static Long requireUserId(ShopSphereUserDetails principal) {
        if (principal == null) {
            throw new InsufficientAuthenticationException("Authentication is required.");
        }
        return principal.getUserId();
    }
}
