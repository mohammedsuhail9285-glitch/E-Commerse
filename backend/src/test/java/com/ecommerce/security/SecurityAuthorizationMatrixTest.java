package com.ecommerce.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.when;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.controller.AdminFinanceController;
import com.ecommerce.controller.HealthController;
import com.ecommerce.controller.SellerFinanceController;
import com.ecommerce.dto.HealthResponse;
import com.ecommerce.dto.HealthResponse.DatabaseHealth;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.service.HealthService;
import com.ecommerce.service.SellerFinancialService;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {
        HealthController.class,
        SellerFinanceController.class,
        AdminFinanceController.class
})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class SecurityAuthorizationMatrixTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HealthService healthService;

    @MockitoBean
    private SellerFinancialService financialService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @BeforeEach
    void setUpMockResponses() {
        when(healthService.checkHealth()).thenReturn(new HealthResponse(
                "UP",
                "ecommerce-backend",
                "Backend API is running and database is operational.",
                Instant.now(),
                new DatabaseHealth("UP")
        ));
        when(financialService.getSellerLedger(22L, 0, 20))
                .thenReturn(new PagedResponse<>(java.util.List.of(), 0, 20, 0, 0, true, true));
    }

    @Test
    void guestSellerAndAdminAccessFollowsRoleMatrix() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/seller/finance/ledger"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/seller/finance/ledger")
                        .with(user(principal(22L, Role.SELLER))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/seller/finance/ledger")
                        .with(user(principal(1L, Role.ADMIN))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/payouts"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/payouts")
                        .with(user(principal(22L, Role.SELLER))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/payouts")
                        .with(user(principal(1L, Role.ADMIN))))
                .andExpect(status().isOk());
    }

    @Test
    void protectedAndPublicResponsesIncludeSafeSecurityHeaders() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-cache, no-store, max-age=0, must-revalidate"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"));

        mockMvc.perform(get("/api/admin/payouts"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"));
    }

    private static ShopSphereUserDetails principal(Long id, Role role) {
        User user = new User();
        user.setId(id);
        user.setEmail("security-" + id + "@shopsphere.test");
        user.setFullName("Security Test User");
        user.setPasswordHash("not-used");
        user.setRole(role);
        user.setActive(true);
        return new ShopSphereUserDetails(user);
    }
}
