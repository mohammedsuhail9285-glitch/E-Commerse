package com.ecommerce.controller;

import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.dto.OrderItemResponse;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.SellerOrderPayloads.SellerOrderDashboardStatsResponse;
import com.ecommerce.dto.SellerOrderPayloads.SellerOrderDetailResponse;
import com.ecommerce.dto.SellerOrderPayloads.SellerOrderSummaryResponse;
import com.ecommerce.dto.ShippingAddressResponse;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.security.JwtAuthenticationFilter;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.RestAccessDeniedHandler;
import com.ecommerce.security.RestAuthenticationEntryPoint;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.security.ShopSphereUserDetailsService;
import com.ecommerce.security.TokenRevocationService;
import com.ecommerce.service.SellerOrderService;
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

@WebMvcTest(SellerOrderController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class SellerOrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SellerOrderService sellerOrderService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @Test
    void enforcesRoleSellerAuthenticationCsrfAndPrivacyRules() throws Exception {
        ShopSphereUserDetails customer = principalFor(11L, "cust@example.com", Role.CUSTOMER);
        ShopSphereUserDetails admin = principalFor(1L, "admin@example.com", Role.ADMIN);
        ShopSphereUserDetails seller = principalFor(22L, "seller@example.com", Role.SELLER);

        mockMvc.perform(get("/api/seller/orders"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/seller/orders").with(user(customer)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/seller/orders").with(user(admin)))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/seller/orders/SHOP-2026-000100-S1/status")
                        .with(user(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isForbidden());

        SellerOrderDashboardStatsResponse stats = new SellerOrderDashboardStatsResponse(
                4L, 1L, 1L, 0L, 1L, 1L, 0L, 2L,
                new BigDecimal("2500.00"), new BigDecimal("2375.00")
        );
        when(sellerOrderService.getSellerOrderDashboardStats(22L)).thenReturn(stats);

        mockMvc.perform(get("/api/seller/orders/stats").with(user(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionableOrders").value(2))
                .andExpect(jsonPath("$.paidNetEarnings").value(2375.00));

        SellerOrderSummaryResponse summary = new SellerOrderSummaryResponse(
                9L, "SHOP-2026-000100-S1", "SHOP-2026-000100",
                OrderStatus.CONFIRMED, PaymentMethod.RAZORPAY, PaymentStatus.PAID,
                "Kavya", "Coimbatore", "Tamil Nadu",
                2, new BigDecimal("1200.00"), new BigDecimal("5.00"),
                new BigDecimal("60.00"), new BigDecimal("1140.00"),
                null, null, false, null, null, Instant.now(), Instant.now()
        );
        when(sellerOrderService.getSellerOrders(eq(22L), any(), any(), any(), any(), any(), eq(0), eq(15)))
                .thenReturn(new PagedResponse<>(List.of(summary), 0, 15, 1, 1, true, true));

        mockMvc.perform(get("/api/seller/orders").with(user(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].subOrderNumber").value("SHOP-2026-000100-S1"))
                .andExpect(jsonPath("$.content[0].customerEmail").doesNotExist());

        SellerOrderDetailResponse shippedDetail = new SellerOrderDetailResponse(
                9L, "SHOP-2026-000100-S1", "SHOP-2026-000100",
                OrderStatus.SHIPPED, PaymentMethod.RAZORPAY, PaymentStatus.PAID,
                "Kavya", "+91 9876543210",
                new ShippingAddressResponse("10 Main Rd", null, "Coimbatore", "Tamil Nadu", "641001", "India"),
                2, new BigDecimal("1200.00"), new BigDecimal("5.00"),
                new BigDecimal("60.00"), new BigDecimal("1140.00"),
                "TRK-7788", "DTDC", null, Instant.now(), Instant.now(), Instant.now(), null, null,
                Instant.now(), Instant.now(),
                List.of(new OrderItemResponse(
                        1L, 55L, "Millet Cookies", "MLT-01", "Kovai", null,
                        new BigDecimal("600.00"), 2, new BigDecimal("1200.00"),
                        10L, "Kovai Naturals", "SHOP-2026-000100-S1"
                )),
                List.of(OrderStatus.DELIVERED),
                false, false, null, null
        );
        when(sellerOrderService.updateSellerOrderStatus(eq(22L), eq("SHOP-2026-000100-S1"), any()))
                .thenReturn(shippedDetail);

        mockMvc.perform(patch("/api/seller/orders/SHOP-2026-000100-S1/status")
                        .with(user(seller))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHIPPED\",\"trackingNumber\":\"TRK-7788\",\"carrierName\":\"DTDC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHIPPED"))
                .andExpect(jsonPath("$.trackingNumber").value("TRK-7788"))
                .andExpect(jsonPath("$.customerEmail").doesNotExist())
                .andExpect(jsonPath("$.cancellable").value(false));

        verify(sellerOrderService).updateSellerOrderStatus(eq(22L), eq("SHOP-2026-000100-S1"), any());

        when(sellerOrderService.updateSellerOrderStatus(eq(22L), eq("SHOP-2026-000100-S2"), any()))
                .thenThrow(new ForbiddenOperationException("Paid orders cannot be cancelled directly by sellers yet."));

        mockMvc.perform(patch("/api/seller/orders/SHOP-2026-000100-S2/status")
                        .with(user(seller))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", not("")));
    }

    private static ShopSphereUserDetails principalFor(Long id, String email, Role role) {
        User u = new User();
        u.setId(id);
        u.setFullName("User " + id);
        u.setEmail(email);
        u.setPasswordHash("hashed");
        u.setRole(role);
        u.setActive(true);
        return new ShopSphereUserDetails(u);
    }
}
