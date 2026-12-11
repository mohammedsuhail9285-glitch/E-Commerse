package com.ecommerce.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.controller.AdminController;
import com.ecommerce.controller.AuthController;
import com.ecommerce.controller.OrderController;
import com.ecommerce.controller.PaymentController;
import com.ecommerce.controller.ProductController;
import com.ecommerce.dto.AdminOrderDetailResponse;
import com.ecommerce.dto.AuthResponse;
import com.ecommerce.dto.OrderItemResponse;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.ProductPermanentDeleteResponse;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.dto.ShippingAddressResponse;
import com.ecommerce.dto.UserResponse;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.service.AdminDashboardService;
import com.ecommerce.service.AdminOrderService;
import com.ecommerce.service.AuthService;
import com.ecommerce.service.CodCollectionService;
import com.ecommerce.service.AuthService.AuthResult;
import com.ecommerce.service.OrderService;
import com.ecommerce.service.OrderService.OrderPlacementResult;
import com.ecommerce.service.PaymentService;
import com.ecommerce.service.ProductImageService;
import com.ecommerce.service.ProductService;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@WebMvcTest({
        AuthController.class,
        OrderController.class,
        PaymentController.class,
        ProductController.class,
        AdminController.class
})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
@TestPropertySource(properties = {
        "app.security.jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef",
        "app.security.jwt.cookie-secure=true",
        "app.security.jwt.cookie-same-site=None",
        "app.security.jwt.require-persistent-secret=true"
})
@org.springframework.test.context.ContextConfiguration(classes = com.ecommerce.EcommerceApplication.class)
class CsrfProtectionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JsonMapper jsonMapper;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private PaymentService paymentService;

    @MockitoBean
    private ProductService productService;

    @MockitoBean
    private ProductImageService productImageService;

    @MockitoBean
    private AdminDashboardService adminDashboardService;

    @MockitoBean
    private AdminOrderService adminOrderService;

    @MockitoBean
    private CodCollectionService codCollectionService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    private Cookie customerAuthCookie;
    private Cookie adminAuthCookie;

    @BeforeEach
    void setUpAuthCookies() {
        User customer = userFor(10L, "customer@example.com", Role.CUSTOMER);
        User admin = userFor(1L, "admin@example.com", Role.ADMIN);

        when(userDetailsService.loadUserByUsername("customer@example.com"))
                .thenReturn(new ShopSphereUserDetails(customer));
        when(userDetailsService.loadUserByUsername("admin@example.com"))
                .thenReturn(new ShopSphereUserDetails(admin));

        customerAuthCookie = new Cookie(jwtService.getCookieName(), jwtService.generateToken(customer));
        adminAuthCookie = new Cookie(jwtService.getCookieName(), jwtService.generateToken(admin));
    }

    @Test
    void csrfEndpointIssuesHttpOnlySameSiteNoneSecureCookieAndJsonToken() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                        containsString("XSRF-TOKEN="),
                        containsString("HttpOnly"),
                        containsString("Secure")
                )))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
                .andReturn();

        Cookie xsrfCookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrfCookie).isNotNull();
        assertThat(xsrfCookie.isHttpOnly()).isTrue();
        assertThat(xsrfCookie.getSecure()).isTrue();
        assertThat(xsrfCookie.getPath()).isEqualTo("/");
        assertThat(xsrfCookie.getAttribute("SameSite")).isEqualTo("None");
    }

    @Test
    void loginAndRegisterAlwaysRequireValidCsrfTokenEvenWithoutAuthCookie() throws Exception {
        UserResponse userDto = new UserResponse(
                10L, "Ananya Iyer", "ananya@example.com", null,
                Role.CUSTOMER, true, Instant.now()
        );
        when(authService.login(any()))
                .thenReturn(new AuthResult(new AuthResponse(userDto, true, "Login successful.", 86400), "jwt.login"));
        when(authService.register(any()))
                .thenReturn(new AuthResult(new AuthResponse(userDto, true, "Registration successful.", 86400), "jwt.reg"));

        String loginPayload = """
                { "email": "ananya@example.com", "password": "StrongPassword123" }
                """;
        String registerPayload = """
                {
                  "fullName": "Ananya Iyer",
                  "email": "ananya@example.com",
                  "password": "StrongPassword123"
                }
                """;

        // Anonymous POST /api/auth/login and /api/auth/register without CSRF MUST be rejected -> 403
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("Invalid or missing security token. Please refresh the page and try again."));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("Invalid or missing security token. Please refresh the page and try again."));

        CsrfBundle csrf = fetchCsrfBundle();

        // With valid XSRF-TOKEN cookie + X-XSRF-TOKEN header -> 200 / 201
        mockMvc.perform(post("/api/auth/login")
                        .cookie(csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("shopsphere_auth=")))
                .andExpect(jsonPath("$.authenticated").value(true));

        mockMvc.perform(post("/api/auth/register")
                        .cookie(csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("shopsphere_auth=")))
                .andExpect(jsonPath("$.authenticated").value(true));
    }

    @Test
    void authenticatedMutationsRejectMissingCsrfAndAcceptValidCrossOriginCsrfToken() throws Exception {
        CsrfBundle csrf = fetchCsrfBundle();

        // Missing CSRF token with auth cookie -> 403
        mockMvc.perform(post("/api/auth/logout").cookie(customerAuthCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("Invalid or missing security token. Please refresh the page and try again."));

        // Valid XSRF-TOKEN cookie + X-XSRF-TOKEN header -> 200
        mockMvc.perform(post("/api/auth/logout")
                        .cookie(customerAuthCookie, csrf.cookie())
                        .header(csrf.headerName(), csrf.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Logged out successfully."));

        // Admin product creation: rejected without CSRF, allowed with CSRF
        ProductResponse created = new ProductResponse(
                2L, "Keyboard", "Mechanical", new BigDecimal("4999.00"),
                "Electronics", "Keychron", "ELC-10", "https://example.com/kb.jpg",
                10, true, Instant.now(), Instant.now()
        );
        when(productService.createProduct(any())).thenReturn(created);
        String productPayload = """
                {
                  "name": "Keyboard",
                  "description": "Mechanical",
                  "price": 4999.00,
                  "category": "Electronics",
                  "brand": "Keychron",
                  "sku": "ELC-10",
                  "stockQuantity": 10
                }
                """;

        mockMvc.perform(post("/api/products")
                        .cookie(adminAuthCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productPayload))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/products")
                        .cookie(adminAuthCookie, csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value("ELC-10"));

        when(productService.permanentlyDeleteProduct(2L)).thenReturn(
                new ProductPermanentDeleteResponse(true, 2L, "Keyboard", "ELC-10", "Deleted")
        );
        mockMvc.perform(delete("/api/products/2/permanent")
                        .cookie(adminAuthCookie))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/products/2/permanent")
                        .cookie(adminAuthCookie, csrf.cookie())
                        .header(csrf.headerName(), csrf.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(true));

        // Admin product image upload & deletion: rejected without CSRF, allowed with CSRF
        MockMultipartFile uploadPart = new MockMultipartFile("files", "photo.jpg", "image/jpeg", new byte[]{1, 2, 3});
        when(productImageService.uploadImages(2L, List.of(uploadPart), null)).thenReturn(created);
        when(productImageService.uploadImages(org.mockito.ArgumentMatchers.eq(2L), any(), any())).thenReturn(created);
        when(productImageService.deleteImage(2L, 5L)).thenReturn(created);

        mockMvc.perform(multipart("/api/products/2/images")
                        .file(uploadPart)
                        .cookie(adminAuthCookie))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/api/products/2/images")
                        .file(uploadPart)
                        .cookie(adminAuthCookie, csrf.cookie())
                        .header(csrf.headerName(), csrf.token()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(2));

        mockMvc.perform(delete("/api/products/2/images/5")
                        .cookie(adminAuthCookie))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/products/2/images/5")
                        .cookie(adminAuthCookie, csrf.cookie())
                        .header(csrf.headerName(), csrf.token()))
                .andExpect(status().isOk());

        // Admin order status transition: rejected without CSRF, allowed with CSRF
        AdminOrderDetailResponse updatedOrder = new AdminOrderDetailResponse(
                1L, "SHOP-2026-000001", OrderStatus.CONFIRMED, PaymentMethod.COD, PaymentStatus.UNPAID,
                "Ananya Iyer", "ananya@example.com", "9876543210", true,
                new ShippingAddressResponse("12 Residency Road", null, "Bengaluru", "Karnataka", "560025", "India"),
                1, new BigDecimal("4999.00"), new BigDecimal("4999.00"),
                List.of(new OrderItemResponse(1L, 2L, "Keyboard", "ELC-10", "Keychron", null,
                        new BigDecimal("4999.00"), 1, new BigDecimal("4999.00"))),
                null, null, Instant.now(), Instant.now(), List.of(OrderStatus.PROCESSING)
        );
        when(adminOrderService.updateOrderStatus("SHOP-2026-000001", OrderStatus.CONFIRMED)).thenReturn(updatedOrder);

        mockMvc.perform(patch("/api/admin/orders/SHOP-2026-000001/status")
                        .cookie(adminAuthCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/admin/orders/SHOP-2026-000001/status")
                        .cookie(adminAuthCookie, csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        // Admin password rotation: rejected without CSRF, allowed with CSRF
        String changePasswordPayload = """
                {
                  "currentPassword": "OldPassword!2026",
                  "newPassword": "NewPassword!2026",
                  "confirmPassword": "NewPassword!2026"
                }
                """;
        mockMvc.perform(post("/api/admin/account/change-password")
                        .cookie(adminAuthCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordPayload))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/account/change-password")
                        .cookie(adminAuthCookie, csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordPayload))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(jsonPath("$.reauthenticationRequired").value(true));
    }

    @Test
    void cookieLessGuestCheckoutAndRazorpayWebhookRemainCompatibleWithoutBreakingAuthenticatedGuards() throws Exception {
        OrderResponse guestOrder = new OrderResponse(
                1L, "SHOP-2026-000002", OrderStatus.PLACED, PaymentMethod.COD, PaymentStatus.UNPAID,
                "Guest Buyer", "guest@example.com", "9876543210",
                new ShippingAddressResponse("12 Residency Road", null, "Bengaluru", "Karnataka", "560025", "India"),
                1, new BigDecimal("1999.00"), new BigDecimal("1999.00"),
                List.of(new OrderItemResponse(1L, 5L, "Mouse", "ACC-01", "Logitech", null,
                        new BigDecimal("1999.00"), 1, new BigDecimal("1999.00"))),
                null, null, Instant.now(), Instant.now()
        );
        when(orderService.placeOrder(any(), any())).thenReturn(new OrderPlacementResult(guestOrder, true));
        when(orderService.lookupGuestOrder("SHOP-2026-000002", "guest@example.com")).thenReturn(guestOrder);
        when(paymentService.processWebhook(any(), any(), nullable(String.class)))
                .thenReturn("Webhook processed (payment.captured)");

        String orderPayload = """
                {
                  "customerName": "Guest Buyer",
                  "customerEmail": "guest@example.com",
                  "customerPhone": "9876543210",
                  "shippingAddress": {
                    "addressLine1": "12 Residency Road",
                    "city": "Bengaluru",
                    "state": "Karnataka",
                    "postalCode": "560025",
                    "country": "India"
                  },
                  "items": [{ "productId": 5, "quantity": 1 }]
                }
                """;

        // Cookie-less guest COD order works (preserves Safari/Incognito third-party-cookie-blocked guests)
        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNumber").value("SHOP-2026-000002"));

        // Cookie-authenticated user placing an order STILL requires CSRF
        mockMvc.perform(post("/api/orders")
                        .cookie(customerAuthCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPayload))
                .andExpect(status().isForbidden());

        // Cookie-less guest lookup works
        mockMvc.perform(post("/api/orders/lookup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderNumber\":\"SHOP-2026-000002\",\"customerEmail\":\"guest@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNumber").value("SHOP-2026-000002"));

        // Razorpay server webhook remains CSRF-exempt even if stray cookies aren't present
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Razorpay-Signature", "sig_valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event\":\"payment.captured\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, not(containsString("XSRF-TOKEN"))))
                .andExpect(jsonPath("$.status").value("Webhook processed (payment.captured)"));
    }

    private CsrfBundle fetchCsrfBundle() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();

        Cookie xsrfCookie = result.getResponse().getCookie("XSRF-TOKEN");
        JsonNode json = jsonMapper.readTree(result.getResponse().getContentAsString());
        return new CsrfBundle(
                xsrfCookie,
                json.get("headerName").asString(),
                json.get("token").asString()
        );
    }

    private static User userFor(Long id, String email, Role role) {
        User u = new User();
        u.setId(id);
        u.setFullName("Test User");
        u.setEmail(email);
        u.setPasswordHash("hashed");
        u.setRole(role);
        u.setActive(true);
        return u;
    }

    private record CsrfBundle(Cookie cookie, String headerName, String token) {
    }
}
