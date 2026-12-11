package com.ecommerce.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.SellerLedgerEntryResponse;
import com.ecommerce.dto.SellerPayoutResponse;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.SellerEarningsEntryType;
import com.ecommerce.entity.SellerPayoutStatus;
import com.ecommerce.entity.User;
import com.ecommerce.security.JwtAuthenticationFilter;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.RestAccessDeniedHandler;
import com.ecommerce.security.RestAuthenticationEntryPoint;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.security.ShopSphereUserDetailsService;
import com.ecommerce.security.TokenRevocationService;
import com.ecommerce.service.SellerFinancialService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {SellerFinanceController.class, AdminFinanceController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class,
        TokenRevocationService.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
class FinancialControllerSecurityTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean SellerFinancialService financialService;
    @MockitoBean ShopSphereUserDetailsService userDetailsService;

    @Test
    void sellerFinancialReadsAreAuthenticatedRoleScopedAndOwnedByPrincipal() throws Exception {
        ShopSphereUserDetails seller = principal(22L, Role.SELLER);
        ShopSphereUserDetails admin = principal(1L, Role.ADMIN);
        SellerLedgerEntryResponse entry = new SellerLedgerEntryResponse(99L, SellerEarningsEntryType.EARNING_CREDIT,
                new BigDecimal("10.00"), "INR", "SELLER_ORDER_DELIVERED", null, "SHOP-S1",
                new BigDecimal("0.00"), new BigDecimal("0.00"), null, "System", Instant.now());
        when(financialService.getSellerLedgerEntry(22L, 99L)).thenReturn(entry);
        when(financialService.getSellerLedger(22L, 0, 20)).thenReturn(new PagedResponse<>(List.of(), 0, 20, 0, 0, true, true));

        mockMvc.perform(get("/api/seller/finance/ledger")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/seller/finance/ledger").with(user(admin))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/seller/finance/ledger").with(user(seller))).andExpect(status().isOk());
        mockMvc.perform(get("/api/seller/finance/ledger/99").with(user(seller))).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/payouts").with(user(seller))).andExpect(status().isForbidden());
        verify(financialService).getSellerLedgerEntry(22L, 99L);
    }

    @Test
    void payoutMutationsRequireAdminRoleAndCsrf() throws Exception {
        ShopSphereUserDetails seller = principal(22L, Role.SELLER);
        ShopSphereUserDetails admin = principal(1L, Role.ADMIN);
        SellerPayoutResponse payout = new SellerPayoutResponse(3L, 15L, "North Shop", new BigDecimal("25.00"),
                "INR", SellerPayoutStatus.APPROVED, "request-3", Instant.now(), "Admin", Instant.now(),
                "Admin", null, null, null, null);
        when(financialService.approvePayoutResponse(3L, 1L)).thenReturn(payout);

        mockMvc.perform(post("/api/admin/payouts/3/approve").with(user(seller)).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/payouts/3/approve").with(user(admin)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/payouts/3/approve").with(user(admin)).with(csrf()))
                .andExpect(status().isOk());
        verify(financialService).approvePayoutResponse(3L, 1L);
    }

    private static ShopSphereUserDetails principal(Long id, Role role) {
        User user = new User(); user.setId(id); user.setEmail("user" + id + "@shopsphere.test");
        user.setFullName("Test User"); user.setPasswordHash("not-used"); user.setRole(role); user.setActive(true);
        return new ShopSphereUserDetails(user);
    }
}
