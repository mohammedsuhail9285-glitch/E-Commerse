package com.ecommerce.controller;

import com.ecommerce.dto.CancelPendingOrderRequest;
import com.ecommerce.dto.CreatePaymentOrderRequest;
import com.ecommerce.dto.CreatePaymentOrderResponse;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.PaymentResponse;
import com.ecommerce.dto.RecordPaymentFailureRequest;
import com.ecommerce.dto.VerifyPaymentRequest;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.PaymentService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for Razorpay order creation, server-side signature verification,
 * failure/cancellation tracking, and webhook verification.
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/create-order")
    public ResponseEntity<CreatePaymentOrderResponse> createRazorpayOrder(
            @Valid @RequestBody CreatePaymentOrderRequest request,
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return ResponseEntity.ok(
                paymentService.createRazorpayOrder(request, principal != null ? principal.getUser() : null)
        );
    }

    @PostMapping("/verify")
    public ResponseEntity<PaymentResponse> verifyPayment(
            @Valid @RequestBody VerifyPaymentRequest request,
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return ResponseEntity.ok(
                paymentService.verifyPayment(request, principal != null ? principal.getUser() : null)
        );
    }

    @PostMapping("/failure")
    public ResponseEntity<PaymentResponse> recordFailure(
            @Valid @RequestBody RecordPaymentFailureRequest request,
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return ResponseEntity.ok(
                paymentService.recordPaymentFailure(request, principal != null ? principal.getUser() : null)
        );
    }

    @PostMapping("/orders/{orderNumber}/cancel")
    public ResponseEntity<OrderResponse> cancelPendingOrder(
            @PathVariable String orderNumber,
            @RequestBody(required = false) CancelPendingOrderRequest request,
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        String guestEmail = request != null ? request.customerEmail() : null;
        return ResponseEntity.ok(
                paymentService.cancelPendingOrder(
                        orderNumber,
                        guestEmail,
                        principal != null ? principal.getUser() : null
                )
        );
    }

    @PostMapping("/webhook")
    public ResponseEntity<Map<String, String>> handleWebhook(
            @RequestBody String rawPayload,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signatureHeader,
            @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventIdHeader
    ) {
        String outcome = paymentService.processWebhook(rawPayload, signatureHeader, eventIdHeader);
        return ResponseEntity.ok(Map.of("status", outcome));
    }
}
