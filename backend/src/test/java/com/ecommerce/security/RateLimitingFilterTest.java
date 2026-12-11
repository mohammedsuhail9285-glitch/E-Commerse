package com.ecommerce.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.controller.AuthController;
import com.ecommerce.controller.OrderController;
import com.ecommerce.controller.PaymentController;
import com.ecommerce.controller.SellerController;
import com.ecommerce.dto.AuthResponse;
import com.ecommerce.dto.OrderItemResponse;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.SellerAuthResponse;
import com.ecommerce.dto.SellerKycDocumentResponse;
import com.ecommerce.dto.SellerProfileResponse;
import com.ecommerce.dto.ShippingAddressResponse;
import com.ecommerce.dto.UserResponse;
import com.ecommerce.entity.BusinessType;
import com.ecommerce.entity.KycDocumentType;
import com.ecommerce.entity.KycVerificationStatus;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.service.AuthService;
import com.ecommerce.service.AuthService.AuthResult;
import com.ecommerce.service.OrderService;
import com.ecommerce.service.OrderService.OrderPlacementResult;
import com.ecommerce.service.PaymentService;
import com.ecommerce.service.SellerAccountService;
import com.ecommerce.service.SellerAccountService.SellerAuthResult;
import com.ecommerce.service.SellerKycService;
import jakarta.servlet.FilterChain;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.apache.catalina.Valve;
import org.apache.catalina.connector.Connector;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.RemoteIpValve;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

@WebMvcTest({AuthController.class, OrderController.class, PaymentController.class, SellerController.class})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        RateLimitProperties.class
})
@TestPropertySource(properties = {
        "app.cors.allowed-origins=https://shopsphere.pages.dev,http://localhost:5173",
        "app.security.rate-limit.enabled=true",
        "app.security.rate-limit.window-seconds=60",
        "app.security.rate-limit.max-buckets=100",
        "app.security.rate-limit.login-max-requests=2",
        "app.security.rate-limit.register-max-requests=2",
        "app.security.rate-limit.order-lookup-max-requests=2",
        "app.security.rate-limit.checkout-payment-max-requests=2",
        "app.security.rate-limit.password-change-max-requests=2",
        "app.security.rate-limit.kyc-upload-max-requests=2"
})
@org.springframework.test.context.ContextConfiguration(classes = com.ecommerce.EcommerceApplication.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class RateLimitingFilterTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private PaymentService paymentService;

    @MockitoBean
    private SellerAccountService sellerAccountService;

    @MockitoBean
    private SellerKycService sellerKycService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @Test
    void throttlesLoginAttemptsReturns429WithCorsAndIgnoresUntrustedXForwardedFor() throws Exception {
        UserResponse userDto = new UserResponse(1L, "Buyer", "buyer@example.com", null, Role.CUSTOMER, true, Instant.now());
        when(authService.login(any()))
                .thenReturn(new AuthResult(new AuthResponse(userDto, true, "OK", 3600), "tok"));

        String loginPayload = """
                { "email": "buyer@example.com", "password": "Password123" }
                """;

        // Spoofing different X-Forwarded-For values from the same remoteAddr must not bypass rate limits
        for (int i = 1; i <= 2; i++) {
            int attempt = i;
            mockMvc.perform(post("/api/auth/login")
                            .with(csrf())
                            .header("Origin", "https://shopsphere.pages.dev")
                            .header("X-Forwarded-For", "9.9.9." + attempt)
                            .with(req -> {
                                req.setRemoteAddr("198.51.100.10");
                                return req;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginPayload))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .header("Origin", "https://shopsphere.pages.dev")
                        .header("X-Forwarded-For", "9.9.9.99")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.10");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://shopsphere.pages.dev"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.message").value("Too many login attempts. Please wait a moment and try again."));

        // A genuinely distinct client IP gets its own independent bucket
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .header("Origin", "https://shopsphere.pages.dev")
                        .with(req -> {
                            req.setRemoteAddr("203.0.113.42");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk());
    }

    @Test
    void throttlesRegisterLookupAndCheckoutWhileKeepingWebhookExempt() throws Exception {
        when(paymentService.processWebhook(any(), eq("sig"), nullable(String.class)))
                .thenReturn("Webhook processed (payment.captured)");

        UserResponse userDto = new UserResponse(2L, "New User", "new@example.com", null, Role.CUSTOMER, true, Instant.now());
        when(authService.register(any()))
                .thenReturn(new AuthResult(new AuthResponse(userDto, true, "Created", 3600), "tok"));

        String regPayload = """
                {
                  "fullName": "New User",
                  "email": "new@example.com",
                  "password": "StrongPassword123"
                }
                """;
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/auth/register")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(regPayload))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(regPayload))
                .andExpect(status().isTooManyRequests());

        OrderResponse sampleOrder = new OrderResponse(
                1L, "SHOP-2026-000001", OrderStatus.PLACED, PaymentMethod.COD, PaymentStatus.UNPAID,
                "Buyer", "buyer@example.com", "9876543210",
                new ShippingAddressResponse("12 Main St", null, "Bengaluru", "Karnataka", "560025", "India"),
                1, new BigDecimal("999.00"), new BigDecimal("999.00"),
                List.of(new OrderItemResponse(1L, 1L, "Item", "SKU-1", "Brand", null,
                        new BigDecimal("999.00"), 1, new BigDecimal("999.00"))),
                null, null, Instant.now(), Instant.now()
        );
        when(orderService.lookupGuestOrder("SHOP-2026-000001", "buyer@example.com")).thenReturn(sampleOrder);
        when(orderService.placeOrder(any(), any())).thenReturn(new OrderPlacementResult(sampleOrder, true));
        when(paymentService.processWebhook(any(), any(), any())).thenReturn("Webhook processed");

        // Guest order lookup (POST + GET share order-lookup bucket)
        mockMvc.perform(post("/api/orders/lookup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderNumber\":\"SHOP-2026-000001\",\"customerEmail\":\"buyer@example.com\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/orders/SHOP-2026-000001").param("email", "buyer@example.com"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/orders/lookup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderNumber\":\"SHOP-2026-000001\",\"customerEmail\":\"buyer@example.com\"}"))
                .andExpect(status().isTooManyRequests());

        // Checkout & payment share checkout-payment bucket, but webhook stays exempt
        String orderPayload = """
                {
                  "customerName": "Buyer",
                  "customerEmail": "buyer@example.com",
                  "customerPhone": "9876543210",
                  "shippingAddress": {
                    "addressLine1": "12 Main St",
                    "city": "Bengaluru",
                    "state": "Karnataka",
                    "postalCode": "560025",
                    "country": "India"
                  },
                  "items": [{ "productId": 1, "quantity": 1 }]
                }
                """;
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/orders")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(orderPayload))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPayload))
                .andExpect(status().isTooManyRequests());

        for (int i = 0; i < 4; i++) {
            mockMvc.perform(post("/api/payments/webhook")
                            .header("X-Razorpay-Signature", "sig")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"event\":\"payment.captured\"}"))
                    .andExpect(status().isOk());
        }

        // Admin password change attempts are also rate limited
        String changePasswordPayload = """
                {
                  "currentPassword": "OldPassword!2026",
                  "newPassword": "NewPassword!2026",
                  "confirmPassword": "NewPassword!2026"
                }
                """;
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/admin/account/change-password")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(changePasswordPayload))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/admin/account/change-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordPayload))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.message").value("Too many password change attempts. Please wait a moment and try again."));

        UserResponse sellerUser = new UserResponse(9L, "Meera", "meera@shop.in", "+91 9842211000", Role.SELLER, true, Instant.now());
        SellerProfileResponse sellerProfile = new SellerProfileResponse(
                10L, "Kovai Naturals", "kovai-naturals", "Meera", "Kovai Naturals",
                BusinessType.PROPRIETORSHIP, null, "meera@shop.in", "meera@shop.in", "+91 9842211000",
                "10 Main St", null, "Pollachi", "Tamil Nadu", "642001", "Pollachi",
                "AB*****34F", null, SellerApprovalStatus.PENDING_APPROVAL, false, false, false, true,
                BigDecimal.ZERO, null, null, null, null, null, Instant.now(), Instant.now(),
                false, List.of(KycDocumentType.PAN_CARD), List.of()
        );
        when(sellerAccountService.registerSeller(any())).thenReturn(new SellerAuthResult(
                new SellerAuthResponse(sellerUser, sellerProfile, true, "Created", 3600), "tok-seller"
        ));
        String sellerRegPayload = """
                {
                  "ownerName": "Meera",
                  "email": "meera@shop.in",
                  "phone": "+91 9842211000",
                  "password": "StrongSeller!2026",
                  "shopName": "Kovai Naturals",
                  "businessName": "Kovai Naturals",
                  "businessType": "PROPRIETORSHIP",
                  "addressLine1": "10 Main St",
                  "city": "Pollachi",
                  "state": "Tamil Nadu",
                  "postalCode": "642001",
                  "serviceCities": "Pollachi",
                  "panNumber": "ABCDE1234F"
                }
                """;
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/seller/register")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(sellerRegPayload))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post("/api/seller/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sellerRegPayload))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.message").value("Too many seller registration attempts. Please wait a moment and try again."));

        User sellerAccount = new User();
        sellerAccount.setId(9L);
        sellerAccount.setFullName("Meera");
        sellerAccount.setEmail("meera@shop.in");
        sellerAccount.setPasswordHash("hashed");
        sellerAccount.setRole(Role.SELLER);
        sellerAccount.setActive(true);
        ShopSphereUserDetails sellerPrincipal = new ShopSphereUserDetails(sellerAccount);
        when(sellerKycService.uploadSellerDocument(any(), any(), any(), any())).thenReturn(new SellerKycDocumentResponse(
                10L, KycDocumentType.PAN_CARD, "XXXXXX234F", "application/pdf", "pan.pdf", 128L,
                KycVerificationStatus.PENDING, null, null, Instant.now(), Instant.now()
        ));
        MockMultipartFile kycFile = new MockMultipartFile("file", "pan.pdf", "application/pdf", "%PDF-1.7\n".getBytes());
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(multipart("/api/seller/kyc")
                            .file(kycFile)
                            .param("documentType", "PAN_CARD")
                            .with(user(sellerPrincipal))
                            .with(csrf()))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(multipart("/api/seller/kyc")
                        .file(kycFile)
                        .param("documentType", "PAN_CARD")
                        .with(user(sellerPrincipal))
                        .with(csrf()))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.message").value("Too many KYC upload attempts. Please wait a moment and try again."));
    }

    @Test
    void bucketStorageRemainsBoundedUnderIpChurnAndTrustedInternalProxyExtractsRightmostExternalIp() throws Exception {
        RateLimitProperties tightProps = new RateLimitProperties(true, 60, 100, 2, 2, 2, 2);
        RateLimitingFilter directFilter = new RateLimitingFilter(
                tightProps,
                new JsonMapper(),
                Clock.fixed(Instant.parse("2026-12-06T00:00:00Z"), ZoneOffset.UTC)
        );
        FilterChain passThrough = (req, res) -> {};

        for (int i = 0; i < 150; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setServletPath("/api/auth/login");
            req.setRemoteAddr("198.51.100." + (i % 250));
            req.addHeader("X-Forwarded-For", "8.8.8." + i); // must be ignored without trusted proxy
            MockHttpServletResponse res = new MockHttpServletResponse();
            directFilter.doFilter(req, res, passThrough);
        }
        assertThat(directFilter.getBucketCount()).isLessThanOrEqualTo(100);

        // Verify Tomcat RemoteIpValve trusted-proxy right-to-left parsing blocks left-side XFF spoofing
        RemoteIpValve valve = new RemoteIpValve();
        valve.setInternalProxies(
                "10\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}|192\\.168\\.\\d{1,3}\\.\\d{1,3}|127\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}"
        );
        java.util.concurrent.atomic.AtomicReference<String> downstreamRemoteAddr = new java.util.concurrent.atomic.AtomicReference<>();
        Valve terminalValve = mock(Valve.class);
        doAnswer(invocation -> {
            Request downstreamReq = invocation.getArgument(0);
            downstreamRemoteAddr.set(downstreamReq.getRemoteAddr());
            return null;
        }).when(terminalValve).invoke(any(Request.class), any(Response.class));
        valve.setNext(terminalValve);

        Connector connector = new Connector();
        org.apache.coyote.Request coyoteReq = new org.apache.coyote.Request();
        coyoteReq.getMimeHeaders().addValue("X-Forwarded-For").setString("9.9.9.9, 203.0.113.77");
        Request tomcatReq = new Request(connector, coyoteReq);
        tomcatReq.setRemoteAddr("10.0.1.25"); // Render internal reverse proxy IP

        valve.invoke(tomcatReq, new Response(new org.apache.coyote.Response()));
        assertThat(downstreamRemoteAddr.get()).isEqualTo("203.0.113.77");

        // Direct untrusted peer cannot spoof X-Forwarded-For at all
        org.apache.coyote.Request untrustedCoyoteReq = new org.apache.coyote.Request();
        untrustedCoyoteReq.getMimeHeaders().addValue("X-Forwarded-For").setString("203.0.113.99");
        Request untrustedTomcatReq = new Request(connector, untrustedCoyoteReq);
        untrustedTomcatReq.setRemoteAddr("198.51.100.88");

        valve.invoke(untrustedTomcatReq, new Response(new org.apache.coyote.Response()));
        assertThat(downstreamRemoteAddr.get()).isEqualTo("198.51.100.88");

        // Verify seller product image upload rate limiting
        RateLimitProperties imgProps = new RateLimitProperties(true, 60, 100, 10, 5, 15, 15, 5, 10, 2);
        RateLimitingFilter imgFilter = new RateLimitingFilter(
                imgProps,
                new JsonMapper(),
                Clock.fixed(Instant.parse("2026-12-06T00:00:00Z"), ZoneOffset.UTC)
        );
        for (int i = 0; i < 3; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/seller/products/77/images");
            req.setServletPath("/api/seller/products/77/images");
            req.setRemoteAddr("198.51.100.55");
            MockHttpServletResponse res = new MockHttpServletResponse();
            imgFilter.doFilter(req, res, passThrough);
            if (i < 2) {
                assertThat(res.getStatus()).isEqualTo(200);
            } else {
                assertThat(res.getStatus()).isEqualTo(429);
                assertThat(res.getContentAsString()).contains("Too many product image upload attempts");
            }
        }
    }
}
