package com.ecommerce.controller;

import com.ecommerce.dto.AdminDashboardStatsResponse;
import com.ecommerce.dto.AdminOrderDetailResponse;
import com.ecommerce.dto.AdminOrderSummaryResponse;
import com.ecommerce.dto.ChangePasswordRequest;
import com.ecommerce.dto.ChangePasswordResponse;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.RecordCodCollectionRequest;
import com.ecommerce.dto.UpdateOrderStatusRequest;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.security.JwtAuthenticationFilter;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.AdminDashboardService;
import com.ecommerce.service.AdminOrderService;
import com.ecommerce.service.CodCollectionService;
import com.ecommerce.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin-only REST endpoints for store KPI statistics and order lifecycle management.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminDashboardService adminDashboardService;
    private final AdminOrderService adminOrderService;
    private final CodCollectionService codCollectionService;
    private final AuthService authService;
    private final JwtService jwtService;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public AdminController(
            AdminDashboardService adminDashboardService,
            AdminOrderService adminOrderService,
            AuthService authService,
            JwtService jwtService,
            JwtAuthenticationFilter jwtAuthenticationFilter
    ) {
        this(adminDashboardService, adminOrderService, null, authService, jwtService, jwtAuthenticationFilter);
    }

    @Autowired
    public AdminController(
            AdminDashboardService adminDashboardService,
            AdminOrderService adminOrderService,
            CodCollectionService codCollectionService,
            AuthService authService,
            JwtService jwtService,
            JwtAuthenticationFilter jwtAuthenticationFilter
    ) {
        this.adminDashboardService = adminDashboardService;
        this.adminOrderService = adminOrderService;
        this.codCollectionService = codCollectionService;
        this.authService = authService;
        this.jwtService = jwtService;
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @GetMapping("/dashboard/stats")
    public ResponseEntity<AdminDashboardStatsResponse> getDashboardStats() {
        return ResponseEntity.ok(adminDashboardService.getDashboardStats());
    }

    @GetMapping("/orders")
    public ResponseEntity<PagedResponse<AdminOrderSummaryResponse>> listOrders(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) PaymentMethod paymentMethod,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(required = false) Long sellerId,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(
                adminOrderService.getOrders(
                        search,
                        status,
                        paymentMethod,
                        paymentStatus,
                        sellerId,
                        sortDir,
                        page,
                        size
                )
        );
    }

    @GetMapping("/orders/{orderNumber}")
    public ResponseEntity<AdminOrderDetailResponse> getOrderDetails(@PathVariable String orderNumber) {
        return ResponseEntity.ok(adminOrderService.getOrderDetails(orderNumber));
    }

    @PatchMapping("/orders/{orderNumber}/status")
    public ResponseEntity<AdminOrderDetailResponse> updateOrderStatus(
            @PathVariable String orderNumber,
            @Valid @RequestBody UpdateOrderStatusRequest request
    ) {
        return ResponseEntity.ok(adminOrderService.updateOrderStatus(orderNumber, request.status()));
    }

    @PatchMapping("/orders/{orderNumber}/seller-orders/{subOrderNumber}/status")
    public ResponseEntity<AdminOrderDetailResponse> updateSellerOrderStatus(
            @PathVariable String orderNumber,
            @PathVariable String subOrderNumber,
            @Valid @RequestBody UpdateOrderStatusRequest request
    ) {
        return ResponseEntity.ok(
                adminOrderService.updateSellerOrderStatus(orderNumber, subOrderNumber, request)
        );
    }

    @PostMapping("/orders/{orderNumber}/seller-orders/{subOrderNumber}/cod-collection")
    public ResponseEntity<AdminOrderDetailResponse> recordCodCollection(
            @PathVariable String orderNumber,
            @PathVariable String subOrderNumber,
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @Valid @RequestBody RecordCodCollectionRequest request
    ) {
        if (principal == null || principal.getUser() == null) {
            throw new InsufficientAuthenticationException("Administrator authentication is required.");
        }
        codCollectionService.recordCollection(orderNumber, subOrderNumber, request.amount(), principal.getUser());
        return ResponseEntity.ok(adminOrderService.getOrderDetails(orderNumber));
    }

    @PostMapping("/account/change-password")
    public ResponseEntity<ChangePasswordResponse> changePassword(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        if (principal == null) {
            throw new InsufficientAuthenticationException("Authentication is required.");
        }
        String rawToken = jwtAuthenticationFilter.extractToken(httpRequest);
        authService.changeAdminPassword(principal.getUsername(), request, rawToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, jwtService.buildLogoutCookie().toString())
                .body(new ChangePasswordResponse(
                        "Password changed successfully. Please sign in again with your new password.",
                        true
                ));
    }
}
