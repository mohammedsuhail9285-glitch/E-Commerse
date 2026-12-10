package com.ecommerce.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.dto.AdminDashboardStatsResponse;
import com.ecommerce.dto.AdminOrderDetailResponse;
import com.ecommerce.dto.AdminOrderSummaryResponse;
import com.ecommerce.dto.OrderItemResponse;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.RecordCodCollectionRequest;
import com.ecommerce.dto.ShippingAddressResponse;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.security.JwtAuthenticationFilter;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.RestAccessDeniedHandler;
import com.ecommerce.security.RestAuthenticationEntryPoint;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.security.ShopSphereUserDetailsService;
import com.ecommerce.security.TokenRevocationService;
import com.ecommerce.service.AdminDashboardService;
import com.ecommerce.service.AdminOrderService;
import com.ecommerce.service.CodCollectionService;
import com.ecommerce.service.AuthService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdminController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class AdminControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminDashboardService adminDashboardService;

    @MockitoBean
    private AdminOrderService adminOrderService;

    @MockitoBean
    private CodCollectionService codCollectionService;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @Test
    void unauthenticatedAndCustomerRequestsAreBlockedAcrossAllAdminEndpoints() throws Exception {
        ShopSphereUserDetails customer = principalFor(5L, "customer@example.com", Role.CUSTOMER);

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/admin/dashboard/stats")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/orders")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/orders/SHOP-2026-000001")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/admin/orders/SHOP-2026-000001/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/account/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "OldPassword!123",
                                  "newPassword": "NewPassword!123",
                                  "confirmPassword": "NewPassword!123"
                                }
                                """))
                .andExpect(status().isUnauthorized());

        // CUSTOMER role -> 403
        mockMvc.perform(get("/api/admin/dashboard/stats").with(user(customer)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/orders").with(user(customer)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/orders/SHOP-2026-000001").with(user(customer)))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/orders/SHOP-2026-000001/status")
                        .with(user(customer))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/account/change-password")
                        .with(user(customer))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "OldPassword!123",
                                  "newPassword": "NewPassword!123",
                                  "confirmPassword": "NewPassword!123"
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminDashboardStatsAndFilteredOrdersReturnExpectedPayloads() throws Exception {
        ShopSphereUserDetails admin = principalFor(1L, "admin@example.com", Role.ADMIN);

        AdminDashboardStatsResponse stats = new AdminDashboardStatsResponse(
                12L, new BigDecimal("89990.00"), 6L, 10L, 9L,
                4L, 1L, 3L, 2L, 1L, 2L, 2L, 1L,
                7L, 5L, 5L, 5L, 2L
        );
        when(adminDashboardService.getDashboardStats()).thenReturn(stats);

        PagedResponse<AdminOrderSummaryResponse> pageResponse = new PagedResponse<>(
                List.of(new AdminOrderSummaryResponse(
                        1L, "SHOP-2026-000001", "Ananya Iyer", "ananya@example.com",
                        OrderStatus.PLACED, PaymentMethod.COD, PaymentStatus.UNPAID,
                        2, new BigDecimal("29998.00"),
                        Instant.parse("2026-12-04T10:00:00Z"),
                        Instant.parse("2026-12-04T10:00:00Z")
                )),
                1, 5, 6L, 2, false, true
        );
        when(adminOrderService.getOrders(
                eq("ananya"),
                eq(OrderStatus.PLACED),
                eq(PaymentMethod.COD),
                eq(PaymentStatus.UNPAID),
                eq((Long) null),
                eq("asc"),
                eq(1),
                eq(5)
        )).thenReturn(pageResponse);

        mockMvc.perform(get("/api/admin/dashboard/stats").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrders").value(12))
                .andExpect(jsonPath("$.totalRevenue").value(89990.00))
                .andExpect(jsonPath("$.totalCustomers").value(6))
                .andExpect(jsonPath("$.codOrders").value(7))
                .andExpect(jsonPath("$.razorpayOrders").value(5))
                .andExpect(jsonPath("$.deliveredOrders").value(2));

        mockMvc.perform(get("/api/admin/orders")
                        .with(user(admin))
                        .param("search", "ananya")
                        .param("status", "PLACED")
                        .param("paymentMethod", "COD")
                        .param("paymentStatus", "UNPAID")
                        .param("sortDir", "asc")
                        .param("page", "1")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.content[0].orderNumber").value("SHOP-2026-000001"))
                .andExpect(jsonPath("$.content[0].customerEmail").value("ananya@example.com"))
                .andExpect(jsonPath("$.content[0].paymentMethod").value("COD"))
                .andExpect(jsonPath("$.content[0].paymentStatus").value("UNPAID"));

        mockMvc.perform(get("/api/admin/orders")
                        .with(user(admin))
                        .param("status", "INVALID_STATUS"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminOrderDetailsAndStatusUpdatesValidateTransitionsAndErrors() throws Exception {
        ShopSphereUserDetails admin = principalFor(1L, "admin@example.com", Role.ADMIN);

        AdminOrderDetailResponse confirmedDetail = new AdminOrderDetailResponse(
                1L,
                "SHOP-2026-000001",
                OrderStatus.CONFIRMED,
                PaymentMethod.COD,
                PaymentStatus.UNPAID,
                "Ananya Iyer",
                "ananya@example.com",
                "9876543210",
                true,
                new ShippingAddressResponse("12 Residency Road", "Suite 4B", "Bengaluru", "Karnataka", "560025", "India"),
                2,
                new BigDecimal("29998.00"),
                new BigDecimal("29998.00"),
                List.of(new OrderItemResponse(
                        1L, 8L, "Marshall Emberton II", "AUD-MAR-EMB2", "Marshall", null,
                        new BigDecimal("14999.00"), 2, new BigDecimal("29998.00")
                )),
                null,
                null,
                Instant.parse("2026-12-04T10:00:00Z"),
                Instant.parse("2026-12-04T10:05:00Z"),
                List.of(OrderStatus.PROCESSING, OrderStatus.SHIPPED, OrderStatus.CANCELLED)
        );

        when(adminOrderService.getOrderDetails("SHOP-2026-000001")).thenReturn(confirmedDetail);
        when(adminOrderService.getOrderDetails("SHOP-2026-404404"))
                .thenThrow(new ResourceNotFoundException("Order not found."));
        when(adminOrderService.updateOrderStatus("SHOP-2026-000001", OrderStatus.CONFIRMED))
                .thenReturn(confirmedDetail);
        when(adminOrderService.updateOrderStatus("SHOP-2026-000001", OrderStatus.DELIVERED))
                .thenThrow(new BadRequestException("Invalid order status transition from PLACED to DELIVERED."));

        mockMvc.perform(get("/api/admin/orders/SHOP-2026-000001").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNumber").value("SHOP-2026-000001"))
                .andExpect(jsonPath("$.shippingAddress.city").value("Bengaluru"))
                .andExpect(jsonPath("$.allowedNextStatuses[0]").value("PROCESSING"));

        mockMvc.perform(get("/api/admin/orders/SHOP-2026-404404").with(user(admin)))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/admin/orders/SHOP-2026-000001/status")
                        .with(user(admin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentStatus").value("UNPAID"));

        mockMvc.perform(patch("/api/admin/orders/SHOP-2026-000001/status")
                        .with(user(admin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid order status transition from PLACED to DELIVERED."));

        mockMvc.perform(patch("/api/admin/orders/SHOP-2026-000001/status")
                        .with(user(admin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.status").exists());

        when(adminOrderService.updateSellerOrderStatus(eq("SHOP-2026-000001"), eq("SHOP-2026-000001-S1"), any()))
                .thenReturn(confirmedDetail);

        mockMvc.perform(patch("/api/admin/orders/SHOP-2026-000001/seller-orders/SHOP-2026-000001-S1/status")
                        .with(user(admin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHIPPED\",\"trackingNumber\":\"TRK-10\",\"carrierName\":\"Delhivery\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNumber").value("SHOP-2026-000001"));
    }

    @Test
    void adminChangePasswordClearsAuthCookieAndHandlesValidationAndErrors() throws Exception {
        ShopSphereUserDetails admin = principalFor(1L, "admin@example.com", Role.ADMIN);

        doNothing().when(authService).changeAdminPassword(eq("admin@example.com"), any(), any());

        mockMvc.perform(post("/api/admin/account/change-password")
                        .with(user(admin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "OldAdminPass!2026",
                                  "newPassword": "NewAdminPass!2026",
                                  "confirmPassword": "NewAdminPass!2026"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("shopsphere_auth=")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(jsonPath("$.reauthenticationRequired").value(true))
                .andExpect(jsonPath("$.message").value("Password changed successfully. Please sign in again with your new password."));

        verify(authService).changeAdminPassword(eq("admin@example.com"), any(), any());

        mockMvc.perform(post("/api/admin/account/change-password")
                        .with(user(admin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "",
                                  "newPassword": "short",
                                  "confirmPassword": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.currentPassword").exists())
                .andExpect(jsonPath("$.validationErrors.newPassword").exists())
                .andExpect(jsonPath("$.validationErrors.confirmPassword").exists());

        doThrow(new BadRequestException("Current password is incorrect."))
                .when(authService).changeAdminPassword(eq("admin@example.com"), any(), any());

        mockMvc.perform(post("/api/admin/account/change-password")
                        .with(user(admin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "WrongAdminPass!2026",
                                  "newPassword": "NewAdminPass!2026",
                                  "confirmPassword": "NewAdminPass!2026"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Current password is incorrect."));
    }

    @Test
    void codCollectionEndpointRejectsAdminRequestWithoutCsrfToken() throws Exception {
        ShopSphereUserDetails admin = principalFor(1L, "admin@example.com", Role.ADMIN);

        mockMvc.perform(post("/api/admin/orders/SHOP-2026-000010/seller-orders/SHOP-2026-000010-S1/cod-collection")
                        .with(user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10.00}"))
                .andExpect(status().isForbidden());

        org.mockito.Mockito.verifyNoInteractions(codCollectionService);
    }

    @Test
    void onlyAdminsCanRecordCodCollectionAndActorComesFromAuthentication() throws Exception {
        ShopSphereUserDetails admin = principalFor(1L, "admin@example.com", Role.ADMIN);
        ShopSphereUserDetails customer = principalFor(5L, "customer@example.com", Role.CUSTOMER);
        AdminOrderDetailResponse updated = new AdminOrderDetailResponse(
                1L, "SHOP-2026-000010", OrderStatus.SHIPPED, PaymentMethod.COD,
                PaymentStatus.PARTIALLY_PAID, "Test Buyer", "buyer@example.com", "9999999999", true,
                new ShippingAddressResponse("1 Main St", null, "Coimbatore", "Tamil Nadu", "641001", "India"),
                1, new BigDecimal("10.00"), new BigDecimal("10.00"), List.of(), null, null,
                Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-01T10:00:00Z"), List.of()
        );
        when(adminOrderService.getOrderDetails("SHOP-2026-000010")).thenReturn(updated);

        mockMvc.perform(post("/api/admin/orders/SHOP-2026-000010/seller-orders/SHOP-2026-000010-S1/cod-collection")
                        .with(user(customer))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10.00}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/orders/SHOP-2026-000010/seller-orders/SHOP-2026-000010-S1/cod-collection")
                        .with(user(admin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("PARTIALLY_PAID"));

        verify(codCollectionService).recordCollection(
                "SHOP-2026-000010", "SHOP-2026-000010-S1", new BigDecimal("10.00"), admin.getUser()
        );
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
}
