package com.ecommerce.controller;

import com.ecommerce.dto.CreateOrderRequest;
import com.ecommerce.dto.OrderLookupRequest;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.OrderSummaryResponse;
import com.ecommerce.entity.Role;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.OrderService;
import com.ecommerce.service.OrderService.OrderPlacementResult;
import jakarta.validation.Valid;
import java.util.List;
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

/**
 * REST endpoints for guest and customer checkout, personal order history,
 * verified guest lookup, and admin order oversight.
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> placeOrder(
            @Valid @RequestBody CreateOrderRequest request,
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        OrderPlacementResult result = orderService.placeOrder(
                request,
                principal != null ? principal.getUser() : null
        );
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.order());
    }

    @PostMapping("/lookup")
    public ResponseEntity<OrderResponse> lookupOrder(@Valid @RequestBody OrderLookupRequest request) {
        return ResponseEntity.ok(
                orderService.lookupGuestOrder(request.orderNumber(), request.customerEmail())
        );
    }

    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN', 'SELLER')")
    @GetMapping("/my-orders")
    public ResponseEntity<List<OrderSummaryResponse>> getMyOrders(
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        if (principal == null) {
            throw new InsufficientAuthenticationException("Authentication is required.");
        }
        return ResponseEntity.ok(orderService.getCustomerOrders(principal.getUserId()));
    }

    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN', 'SELLER')")
    @GetMapping("/my-orders/{orderNumber}")
    public ResponseEntity<OrderResponse> getMyOrderDetails(
            @PathVariable String orderNumber,
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        if (principal == null) {
            throw new InsufficientAuthenticationException("Authentication is required.");
        }
        return ResponseEntity.ok(
                orderService.getOrderForAuthenticatedUser(
                        orderNumber,
                        principal.getUserId(),
                        principal.getRole() == Role.ADMIN
                )
        );
    }

    @GetMapping("/{orderNumber}")
    public ResponseEntity<OrderResponse> getOrderByNumber(
            @PathVariable String orderNumber,
            @RequestParam(required = false) String email,
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return ResponseEntity.ok(orderService.getOrderByNumberAuthorized(orderNumber, email, principal));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping
    public ResponseEntity<List<OrderSummaryResponse>> listOrders() {
        return ResponseEntity.ok(orderService.listOrderSummaries());
    }
}
