package com.ecommerce.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.dto.OrderItemResponse;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.OrderSummaryResponse;
import com.ecommerce.dto.ShippingAddressResponse;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.exception.InsufficientStockException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.security.JwtAuthenticationFilter;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.RestAccessDeniedHandler;
import com.ecommerce.security.RestAuthenticationEntryPoint;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.security.ShopSphereUserDetailsService;
import com.ecommerce.security.TokenRevocationService;
import com.ecommerce.service.OrderService;
import com.ecommerce.service.OrderService.OrderPlacementResult;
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

@WebMvcTest(OrderController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @Test
    void placeOrderReturns201WhenRequestIsValid() throws Exception {
        OrderResponse order = sampleOrderResponse();
        when(orderService.placeOrder(any(), any())).thenReturn(new OrderPlacementResult(order, true));

        String payload = """
                {
                  "idempotencyKey": "req-001",
                  "customerName": "Ananya Iyer",
                  "customerEmail": "ananya@example.com",
                  "customerPhone": "9876543210",
                  "shippingAddress": {
                    "addressLine1": "12 Residency Road",
                    "addressLine2": "Suite 4B",
                    "city": "Bengaluru",
                    "state": "Karnataka",
                    "postalCode": "560025",
                    "country": "India"
                  },
                  "paymentMethod": "COD",
                  "items": [
                    { "productId": 8, "quantity": 2 }
                  ]
                }
                """;

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNumber").value("SHOP-2026-000001"))
                .andExpect(jsonPath("$.status").value("PLACED"))
                .andExpect(jsonPath("$.paymentMethod").value("COD"))
                .andExpect(jsonPath("$.paymentStatus").value("UNPAID"))
                .andExpect(jsonPath("$.totalAmount").value(29998.00));
    }

    @Test
    void placeOrderReturns400WhenRazorpayMethodSentToCodEndpoint() throws Exception {
        when(orderService.placeOrder(any(), any()))
                .thenThrow(new BadRequestException("Razorpay orders must be created via /api/payments/create-order."));

        String payload = """
                {
                  "idempotencyKey": "req-rzp-wrong",
                  "customerName": "Ananya Iyer",
                  "customerEmail": "ananya@example.com",
                  "customerPhone": "9876543210",
                  "paymentMethod": "RAZORPAY",
                  "shippingAddress": {
                    "addressLine1": "12 Residency Road",
                    "city": "Bengaluru",
                    "state": "Karnataka",
                    "postalCode": "560025",
                    "country": "India"
                  },
                  "items": [
                    { "productId": 8, "quantity": 1 }
                  ]
                }
                """;

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Razorpay orders must be created via /api/payments/create-order."));
    }

    @Test
    void placeOrderReturns200OnIdempotentReplay() throws Exception {
        when(orderService.placeOrder(any(), any()))
                .thenReturn(new OrderPlacementResult(sampleOrderResponse(), false));

        String payload = """
                {
                  "idempotencyKey": "req-001",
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
                  "items": [
                    { "productId": 8, "quantity": 2 }
                  ]
                }
                """;

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNumber").value("SHOP-2026-000001"));
    }

    @Test
    void placeOrderReturns400OnInvalidCustomerAndAddressFields() throws Exception {
        String invalidPayload = """
                {
                  "customerName": "",
                  "customerEmail": "not-an-email",
                  "customerPhone": "12",
                  "shippingAddress": {
                    "addressLine1": "",
                    "city": "",
                    "state": "",
                    "postalCode": "!",
                    "country": ""
                  },
                  "items": []
                }
                """;

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.customerName").exists())
                .andExpect(jsonPath("$.validationErrors.customerEmail").exists())
                .andExpect(jsonPath("$.validationErrors.customerPhone").exists())
                .andExpect(jsonPath("$.validationErrors['shippingAddress.postalCode']").exists())
                .andExpect(jsonPath("$.validationErrors.items").exists());
    }

    @Test
    void placeOrderReturns409WhenStockIsInsufficient() throws Exception {
        when(orderService.placeOrder(any(), any()))
                .thenThrow(new InsufficientStockException("Insufficient stock for 'Marshall Emberton II'."));

        String payload = """
                {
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
                  "items": [
                    { "productId": 8, "quantity": 50 }
                  ]
                }
                """;

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void guestLookupReturnsOrderWhenEmailMatchesAnd404WhenMismatched() throws Exception {
        when(orderService.lookupGuestOrder("SHOP-2026-000001", "ananya@example.com"))
                .thenReturn(sampleOrderResponse());
        when(orderService.lookupGuestOrder("SHOP-2026-000001", "wrong@example.com"))
                .thenThrow(new ResourceNotFoundException("No order found matching order number and email."));

        mockMvc.perform(post("/api/orders/lookup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "orderNumber": "SHOP-2026-000001", "customerEmail": "ananya@example.com" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNumber").value("SHOP-2026-000001"));

        mockMvc.perform(post("/api/orders/lookup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "orderNumber": "SHOP-2026-000001", "customerEmail": "wrong@example.com" }
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    void getOrderByNumberAndListOrdersEnforceGuestAndAdminAuthorization() throws Exception {
        when(orderService.getOrderByNumberAuthorized(eq("SHOP-2026-000001"), eq(null), eq(null)))
                .thenThrow(new BadRequestException("Customer email is required"));
        when(orderService.getOrderByNumberAuthorized(eq("SHOP-2026-000001"), eq("ananya@example.com"), eq(null)))
                .thenReturn(sampleOrderResponse());
        when(orderService.listOrderSummaries()).thenReturn(List.of(
                new OrderSummaryResponse(
                        1L,
                        "SHOP-2026-000001",
                        OrderStatus.PLACED,
                        PaymentMethod.COD,
                        PaymentStatus.UNPAID,
                        2,
                        new BigDecimal("29998.00"),
                        Instant.parse("2026-12-02T15:00:00Z")
                )
        ));

        mockMvc.perform(get("/api/orders/SHOP-2026-000001"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/orders/SHOP-2026-000001").param("email", "ananya@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNumber").value("SHOP-2026-000001"));

        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/orders").with(user(principalFor(99L, "customer@example.com", Role.CUSTOMER))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/orders").with(user(principalFor(1L, "admin@example.com", Role.ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].orderNumber").value("SHOP-2026-000001"));
    }

    @Test
    void customerMyOrdersReturnsOwnOrdersAndForbidsOtherCustomerOrders() throws Exception {
        ShopSphereUserDetails customerA = principalFor(5L, "alice@example.com", Role.CUSTOMER);
        when(orderService.getCustomerOrders(5L)).thenReturn(List.of(
                new OrderSummaryResponse(
                        1L,
                        "SHOP-2026-000001",
                        OrderStatus.PLACED,
                        PaymentMethod.COD,
                        PaymentStatus.UNPAID,
                        2,
                        new BigDecimal("29998.00"),
                        Instant.parse("2026-12-02T15:00:00Z")
                )
        ));
        when(orderService.getOrderForAuthenticatedUser("SHOP-2026-000001", 5L, false))
                .thenReturn(sampleOrderResponse());
        when(orderService.getOrderForAuthenticatedUser("SHOP-2026-000999", 5L, false))
                .thenThrow(new ForbiddenOperationException("You do not have permission to view this order."));
        when(orderService.getOrderByNumberAuthorized(eq("SHOP-2026-000999"), any(), eq(customerA)))
                .thenThrow(new ForbiddenOperationException("You do not have permission to view this order."));

        mockMvc.perform(get("/api/orders/my-orders"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/orders/my-orders").with(user(customerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].orderNumber").value("SHOP-2026-000001"));

        mockMvc.perform(get("/api/orders/my-orders/SHOP-2026-000001").with(user(customerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNumber").value("SHOP-2026-000001"));

        mockMvc.perform(get("/api/orders/my-orders/SHOP-2026-000999").with(user(customerA)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/orders/SHOP-2026-000999").with(user(customerA)))
                .andExpect(status().isForbidden());
    }

    @Test
    void sellerCanViewOwnPersonalOrdersAndIsBlockedFromOthersAndAdminOrderList() throws Exception {
        ShopSphereUserDetails seller = principalFor(21L, "seller-buyer@example.com", Role.SELLER);
        when(orderService.getCustomerOrders(21L)).thenReturn(List.of(
                new OrderSummaryResponse(
                        11L,
                        "SHOP-2026-000011",
                        OrderStatus.PLACED,
                        PaymentMethod.COD,
                        PaymentStatus.UNPAID,
                        1,
                        new BigDecimal("1999.00"),
                        Instant.parse("2026-12-09T10:00:00Z")
                )
        ));
        when(orderService.getOrderForAuthenticatedUser("SHOP-2026-000011", 21L, false))
                .thenReturn(sampleOrderResponse());
        when(orderService.getOrderForAuthenticatedUser("SHOP-2026-000999", 21L, false))
                .thenThrow(new ForbiddenOperationException("You do not have permission to view this order."));

        mockMvc.perform(get("/api/orders/my-orders").with(user(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].orderNumber").value("SHOP-2026-000011"));

        mockMvc.perform(get("/api/orders/my-orders/SHOP-2026-000011").with(user(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNumber").value("SHOP-2026-000001"));

        mockMvc.perform(get("/api/orders/my-orders/SHOP-2026-000999").with(user(seller)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/orders").with(user(seller)))
                .andExpect(status().isForbidden());
    }

    private static ShopSphereUserDetails principalFor(Long id, String email, Role role) {
        User account = new User();
        account.setId(id);
        account.setFullName("Test User");
        account.setEmail(email);
        account.setPasswordHash("hashed");
        account.setRole(role);
        account.setActive(true);
        return new ShopSphereUserDetails(account);
    }

    private static OrderResponse sampleOrderResponse() {
        return new OrderResponse(
                1L,
                "SHOP-2026-000001",
                OrderStatus.PLACED,
                PaymentMethod.COD,
                PaymentStatus.UNPAID,
                "Ananya Iyer",
                "ananya@example.com",
                "9876543210",
                new ShippingAddressResponse(
                        "12 Residency Road",
                        "Suite 4B",
                        "Bengaluru",
                        "Karnataka",
                        "560025",
                        "India"
                ),
                2,
                new BigDecimal("29998.00"),
                new BigDecimal("29998.00"),
                List.of(new OrderItemResponse(
                        1L,
                        8L,
                        "Marshall Emberton II Portable Speaker",
                        "AUD-MAR-EMB2",
                        "Marshall",
                        "https://example.com/speaker.jpg",
                        new BigDecimal("14999.00"),
                        2,
                        new BigDecimal("29998.00")
                )),
                null,
                null,
                Instant.parse("2026-12-02T15:00:00Z"),
                Instant.parse("2026-12-02T15:00:00Z")
        );
    }
}
