package com.ecommerce.controller;

import com.ecommerce.dto.CreateOrderRequest;
import com.ecommerce.dto.OrderLookupRequest;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.OrderSummaryResponse;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.service.OrderService;
import com.ecommerce.service.OrderService.OrderPlacementResult;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for guest checkout and verified guest order retrieval.
 * Public order listing is disabled by default until Phase 5 authentication is implemented.
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;
    private final boolean devListEnabled;

    public OrderController(
            OrderService orderService,
            @Value("${app.orders.dev-list-enabled:false}") boolean devListEnabled
    ) {
        this.orderService = orderService;
        this.devListEnabled = devListEnabled;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> placeOrder(@Valid @RequestBody CreateOrderRequest request) {
        OrderPlacementResult result = orderService.placeOrder(request);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.order());
    }

    @PostMapping("/lookup")
    public ResponseEntity<OrderResponse> lookupOrder(@Valid @RequestBody OrderLookupRequest request) {
        return ResponseEntity.ok(
                orderService.lookupGuestOrder(request.orderNumber(), request.customerEmail())
        );
    }

    @GetMapping("/{orderNumber}")
    public ResponseEntity<OrderResponse> getOrderByNumber(
            @PathVariable String orderNumber,
            @RequestParam(required = false) String email
    ) {
        if (email == null || email.isBlank()) {
            throw new BadRequestException(
                    "Customer email query parameter (?email=) is required for guest order lookup."
            );
        }
        return ResponseEntity.ok(orderService.lookupGuestOrder(orderNumber, email));
    }

    @GetMapping
    public ResponseEntity<List<OrderSummaryResponse>> listOrders() {
        if (!devListEnabled) {
            throw new ForbiddenOperationException(
                    "Public order listing is disabled. Use POST /api/orders/lookup with orderNumber and customerEmail. Authenticated order history will be added in Phase 5."
            );
        }
        return ResponseEntity.ok(orderService.listOrderSummaries());
    }
}
