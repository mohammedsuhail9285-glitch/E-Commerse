package com.ecommerce.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.SellerProductResponse;
import com.ecommerce.entity.ProductApprovalStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.entity.User;
import com.ecommerce.security.JwtAuthenticationFilter;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.RestAccessDeniedHandler;
import com.ecommerce.security.RestAuthenticationEntryPoint;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.security.ShopSphereUserDetailsService;
import com.ecommerce.security.TokenRevocationService;
import com.ecommerce.service.AdminProductModerationService;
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

@WebMvcTest(AdminProductController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class AdminProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminProductModerationService adminProductModerationService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @Test
    void customerSellerAndUnauthenticatedCannotAccessAdminProductModerationEndpoints() throws Exception {
        ShopSphereUserDetails customer = principalFor(5L, "customer@shopsphere.test", Role.CUSTOMER);
        ShopSphereUserDetails seller = principalFor(15L, "seller@shopsphere.test", Role.SELLER);

        mockMvc.perform(get("/api/admin/products")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/admin/products/10/approve")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/products").with(user(customer))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/products").with(user(seller))).andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/products/10/approve")
                        .with(user(seller))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/products/10/reject")
                        .with(user(seller))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Self reject blocked\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanFilterApproveAndRejectProductsWithValidation() throws Exception {
        ShopSphereUserDetails admin = principalFor(1L, "admin@shopsphere.test", Role.ADMIN);
        SellerProductResponse pending = response(10L, ProductApprovalStatus.PENDING_REVIEW, null);
        SellerProductResponse approved = response(10L, ProductApprovalStatus.APPROVED, null);
        SellerProductResponse rejected = response(10L, ProductApprovalStatus.REJECTED, "Product images appear blurry.");

        when(adminProductModerationService.getAdminProducts(
                any(), any(), any(), any(), any(), any(), any(), anyInt(), anyInt()
        )).thenReturn(new PagedResponse<>(List.of(pending), 0, 15, 1L, 1, true, true));

        mockMvc.perform(get("/api/admin/products")
                        .param("approvalStatus", "PENDING_REVIEW")
                        .with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].approvalStatus").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.content[0].sellerName").value("Kovai Naturals"));

        when(adminProductModerationService.approveProduct(10L, "admin@shopsphere.test"))
                .thenReturn(approved);

        mockMvc.perform(patch("/api/admin/products/10/approve")
                        .with(user(admin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("APPROVED"));

        mockMvc.perform(patch("/api/admin/products/10/reject")
                        .with(user(admin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"No\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.reason").exists());

        when(adminProductModerationService.rejectProduct(10L, "admin@shopsphere.test", "Product images appear blurry."))
                .thenReturn(rejected);

        mockMvc.perform(patch("/api/admin/products/10/reject")
                        .with(user(admin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Product images appear blurry.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("REJECTED"))
                .andExpect(jsonPath("$.moderationReason").value("Product images appear blurry."));
    }

    private static ShopSphereUserDetails principalFor(Long id, String email, Role role) {
        User u = new User();
        u.setId(id);
        u.setFullName("User " + id);
        u.setEmail(email);
        u.setPasswordHash("hashed");
        u.setRole(role);
        u.setActive(true);
        u.setTokenVersion(0L);
        return new ShopSphereUserDetails(u);
    }

    private static SellerProductResponse response(
            Long id,
            ProductApprovalStatus status,
            String reason
    ) {
        return new SellerProductResponse(
                id,
                "Cold Pressed Gingelly Oil",
                "Pure sesame oil",
                new BigDecimal("499.00"),
                "Grocery",
                "Kovai Naturals",
                "KOV-SES-" + id,
                "https://res.cloudinary.com/demo/image/upload/v1/oil.jpg",
                12,
                true,
                status,
                reason,
                Instant.now(),
                status == ProductApprovalStatus.PENDING_REVIEW ? null : Instant.now(),
                10L,
                "Kovai Naturals",
                "kovai-naturals",
                false,
                SellerApprovalStatus.APPROVED,
                true,
                Instant.now(),
                Instant.now(),
                List.of()
        );
    }
}
