package com.ecommerce.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.dto.CreatePaymentOrderResponse;
import com.ecommerce.dto.OrderItemResponse;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.PaymentResponse;
import com.ecommerce.dto.ShippingAddressResponse;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.security.JwtAuthenticationFilter;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.RestAccessDeniedHandler;
import com.ecommerce.security.RestAuthenticationEntryPoint;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.security.ShopSphereUserDetailsService;
import com.ecommerce.security.TokenRevocationService;
import com.ecommerce.service.PaymentService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PaymentController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class PaymentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PaymentService paymentService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @Test
    void createPaymentOrderReturnsPublicKeyAndPaiseWithoutExposingSecrets() throws Exception {
        CreatePaymentOrderResponse response = new CreatePaymentOrderResponse(
                sampleOrder(OrderStatus.PENDING_PAYMENT, PaymentStatus.PENDING),
                "rzp_test_public_only",
                "order_rzp_mock123",
                2999800L,
                "INR",
                "RAZORPAY",
                Instant.parse("2026-12-03T16:00:00Z")
        );
        when(paymentService.createRazorpayOrder(any(), any())).thenReturn(response);

        String payload = """
                {
                  "order": {
                    "idempotencyKey": "idem-p6-1",
                    "customerName": "Ananya Iyer",
                    "customerEmail": "ananya@example.com",
                    "customerPhone": "9876543210",
                    "shippingAddress": {
                      "addressLine1": "12 Residency Road",
                      "city": "Bengaluru",
                      "state": "Karnataka",
                      "postalCode": "560025",
                      "country": "India"
                    },
                    "items": [{ "productId": 8, "quantity": 2 }]
                  }
                }
                """;

        mockMvc.perform(post("/api/payments/create-order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keyId").value("rzp_test_public_only"))
                .andExpect(jsonPath("$.razorpayOrderId").value("order_rzp_mock123"))
                .andExpect(jsonPath("$.amountPaise").value(2999800))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.order.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.order.paymentStatus").value("PENDING"))
                .andExpect(jsonPath("$.keySecret").doesNotExist())
                .andExpect(jsonPath("$.webhookSecret").doesNotExist());
    }

    @Test
    void verifyEndpointHandlesValidSignatureInvalidSignatureAndOwnershipDenial() throws Exception {
        PaymentResponse paid = new PaymentResponse(
                true,
                false,
                "Payment verified successfully.",
                "order_rzp_mock123",
                "pay_rzp_mock456",
                PaymentStatus.PAID,
                2999800L,
                "INR",
                Instant.parse("2026-12-03T15:50:00Z"),
                sampleOrder(OrderStatus.CONFIRMED, PaymentStatus.PAID)
        );
        when(paymentService.verifyPayment(any(), eq(null))).thenReturn(paid);

        mockMvc.perform(post("/api/payments/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderNumber": "SHOP-2026-000001",
                                  "razorpayOrderId": "order_rzp_mock123",
                                  "razorpayPaymentId": "pay_rzp_mock456",
                                  "razorpaySignature": "valid_sig",
                                  "customerEmail": "ananya@example.com"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.order.status").value("CONFIRMED"));

        doThrow(new BadRequestException("Invalid Razorpay payment signature."))
                .when(paymentService).verifyPayment(any(), any());

        mockMvc.perform(post("/api/payments/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderNumber": "SHOP-2026-000001",
                                  "razorpayOrderId": "order_rzp_mock123",
                                  "razorpayPaymentId": "pay_rzp_mock456",
                                  "razorpaySignature": "tampered"
                                }
                                """))
                .andExpect(status().isBadRequest());

        ShopSphereUserDetails bob = principalFor(22L, "bob@example.com", Role.CUSTOMER);
        doThrow(new ForbiddenOperationException("Forbidden"))
                .when(paymentService).verifyPayment(any(), any());

        mockMvc.perform(post("/api/payments/verify")
                        .with(user(bob))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderNumber": "SHOP-2026-000001",
                                  "razorpayOrderId": "order_rzp_mock123",
                                  "razorpayPaymentId": "pay_rzp_mock456",
                                  "razorpaySignature": "sig"
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void failureCancelAndWebhookEndpointsValidateInputsAndSignatures() throws Exception {
        when(paymentService.recordPaymentFailure(any(), any())).thenReturn(
                new PaymentResponse(
                        false,
                        false,
                        "Payment failed.",
                        "order_rzp_mock123",
                        null,
                        PaymentStatus.FAILED,
                        2999800L,
                        "INR",
                        null,
                        sampleOrder(OrderStatus.PENDING_PAYMENT, PaymentStatus.FAILED)
                )
        );
        when(paymentService.cancelPendingOrder("SHOP-2026-000001", "ananya@example.com", null))
                .thenReturn(sampleOrder(OrderStatus.CANCELLED, PaymentStatus.CANCELLED));
        when(paymentService.processWebhook(any(), eq("valid_hook_sig"), nullable(String.class)))
                .thenReturn("Webhook processed (payment.captured)");
        when(paymentService.processWebhook(any(), eq("bad_hook_sig"), nullable(String.class)))
                .thenThrow(new BadRequestException("Invalid Razorpay webhook signature."));

        mockMvc.perform(post("/api/payments/failure")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderNumber": "SHOP-2026-000001",
                                  "razorpayOrderId": "order_rzp_mock123",
                                  "errorCode": "GATEWAY_ERROR",
                                  "errorDescription": "Bank timeout",
                                  "cancelled": false,
                                  "customerEmail": "ananya@example.com"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(false))
                .andExpect(jsonPath("$.paymentStatus").value("FAILED"));

        mockMvc.perform(post("/api/payments/orders/SHOP-2026-000001/cancel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerEmail": "ananya@example.com" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Razorpay-Signature", "valid_hook_sig")
                        .header("X-Razorpay-Event-Id", "evt_ctrl_1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event\":\"payment.captured\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("Webhook processed (payment.captured)"));

        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Razorpay-Signature", "bad_hook_sig")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event\":\"payment.captured\"}"))
                .andExpect(status().isBadRequest());
    }

    private static ShopSphereUserDetails principalFor(Long id, String email, Role role) {
        User u = new User();
        u.setId(id);
        u.setFullName("Customer");
        u.setEmail(email);
        u.setPasswordHash("hashed");
        u.setRole(role);
        u.setActive(true);
        return new ShopSphereUserDetails(u);
    }

    private static OrderResponse sampleOrder(OrderStatus orderStatus, PaymentStatus paymentStatus) {
        return new OrderResponse(
                1L,
                "SHOP-2026-000001",
                orderStatus,
                PaymentMethod.RAZORPAY,
                paymentStatus,
                "Ananya Iyer",
                "ananya@example.com",
                "9876543210",
                new ShippingAddressResponse("12 Residency Road", null, "Bengaluru", "Karnataka", "560025", "India"),
                2,
                new BigDecimal("29998.00"),
                new BigDecimal("29998.00"),
                List.of(new OrderItemResponse(
                        1L, 8L, "Marshall Speaker", "AUD-MAR-EMB2", "Marshall", null,
                        new BigDecimal("14999.00"), 2, new BigDecimal("29998.00")
                )),
                paymentStatus == PaymentStatus.PAID ? Instant.now() : null,
                paymentStatus == PaymentStatus.PAID ? null : Instant.now().plusSeconds(900),
                Instant.now(),
                Instant.now()
        );
    }
}
