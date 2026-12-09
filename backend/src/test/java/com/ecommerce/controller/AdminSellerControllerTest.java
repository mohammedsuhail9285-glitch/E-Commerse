package com.ecommerce.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.dto.AdminSellerSummaryResponse;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.SellerKycDocumentResponse;
import com.ecommerce.dto.SellerProfileResponse;
import com.ecommerce.entity.BusinessType;
import com.ecommerce.entity.KycDocumentType;
import com.ecommerce.entity.KycVerificationStatus;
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
import com.ecommerce.service.AdminSellerService;
import com.ecommerce.service.SellerKycService;
import com.ecommerce.service.SellerKycService.KycDocumentDownload;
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

@WebMvcTest(AdminSellerController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class AdminSellerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminSellerService adminSellerService;

    @MockitoBean
    private SellerKycService sellerKycService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @Test
    void unauthenticatedCustomerAndSellerAreBlockedFromAllAdminSellerEndpoints() throws Exception {
        ShopSphereUserDetails customer = principalFor(5L, "customer@example.com", Role.CUSTOMER);
        ShopSphereUserDetails seller = principalFor(15L, "seller@example.com", Role.SELLER);

        mockMvc.perform(get("/api/admin/sellers")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/sellers/15")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/admin/sellers/15/approve")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        // Customer -> 403
        mockMvc.perform(get("/api/admin/sellers").with(user(customer))).andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/sellers/15/approve")
                        .with(user(customer))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        // Seller cannot self-approve or inspect other sellers -> 403
        mockMvc.perform(get("/api/admin/sellers").with(user(seller))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/sellers/15").with(user(seller))).andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/sellers/15/approve")
                        .with(user(seller))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/sellers/15/suspend")
                        .with(user(seller))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Self suspend attempt\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/sellers/15/kyc/9/view").with(user(seller)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanListReviewVerifyKycApproveSuspendAndStreamPrivateDocument() throws Exception {
        ShopSphereUserDetails admin = principalFor(1L, "admin@shopsphere.test", Role.ADMIN);

        AdminSellerSummaryResponse summary = new AdminSellerSummaryResponse(
                15L,
                "Pollachi Spices",
                "pollachi-spices",
                "Arun Kumar",
                "Pollachi Spices LLP",
                BusinessType.LLP,
                "arun@spices.in",
                "Pollachi",
                "Tamil Nadu",
                SellerApprovalStatus.PENDING_APPROVAL,
                false,
                false,
                false,
                new BigDecimal("0.00"),
                2,
                3,
                Instant.now(),
                null
        );
        when(adminSellerService.getSellers(null, null, null, "desc", 0, 10))
                .thenReturn(new PagedResponse<>(List.of(summary), 0, 10, 1, 1, true, true));

        mockMvc.perform(get("/api/admin/sellers").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.content[0].shopName").value("Pollachi Spices"))
                .andExpect(jsonPath("$.content[0].commissionRate").value(0.0));

        // CSRF required for state-changing PATCH
        mockMvc.perform(patch("/api/admin/sellers/15/approve")
                        .with(user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        when(adminSellerService.verifyKycDocument(eq(15L), eq(9L), eq("admin@shopsphere.test"), any()))
                .thenReturn(new SellerKycDocumentResponse(
                        9L,
                        KycDocumentType.PAN_CARD,
                        "XXXX234F",
                        "image/png",
                        "pan.png",
                        512L,
                        KycVerificationStatus.VERIFIED,
                        "Matched cleanly",
                        Instant.now(),
                        Instant.now(),
                        Instant.now()
                ));

        mockMvc.perform(patch("/api/admin/sellers/15/kyc/9")
                        .with(user(admin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"VERIFIED\",\"reviewNotes\":\"Matched cleanly\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("VERIFIED"));

        when(adminSellerService.approveSeller(15L, "admin@shopsphere.test", new BigDecimal("4.50")))
                .thenReturn(sampleProfile(SellerApprovalStatus.APPROVED, true, new BigDecimal("4.50")));

        mockMvc.perform(patch("/api/admin/sellers/15/approve")
                        .with(user(admin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"commissionRate\":4.50}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("APPROVED"))
                .andExpect(jsonPath("$.commissionRate").value(4.5));

        when(adminSellerService.suspendSeller(15L, "admin@shopsphere.test", "Customer compliance review"))
                .thenReturn(sampleProfile(SellerApprovalStatus.SUSPENDED, false, new BigDecimal("4.50")));

        mockMvc.perform(patch("/api/admin/sellers/15/suspend")
                        .with(user(admin))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Customer compliance review\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("SUSPENDED"))
                .andExpect(jsonPath("$.operational").value(false));

        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        when(sellerKycService.downloadDocumentForAdmin(15L, 9L))
                .thenReturn(new KycDocumentDownload(pngBytes, "image/png", "pan.png"));

        mockMvc.perform(get("/api/admin/sellers/15/kyc/9/view").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(pngBytes));
    }

    private static ShopSphereUserDetails principalFor(Long userId, String email, Role role) {
        User user = new User();
        user.setId(userId);
        user.setEmail(email);
        user.setFullName("Test User");
        user.setPasswordHash("hashed");
        user.setRole(role);
        user.setActive(true);
        user.setTokenVersion(0L);
        return new ShopSphereUserDetails(user);
    }

    private static SellerProfileResponse sampleProfile(
            SellerApprovalStatus status,
            boolean operational,
            BigDecimal commissionRate
    ) {
        return new SellerProfileResponse(
                15L,
                "Pollachi Spices",
                "pollachi-spices",
                "Arun Kumar",
                "Pollachi Spices LLP",
                BusinessType.LLP,
                "Fresh spices",
                "arun@spices.in",
                "care@spices.in",
                "+91 9842200011",
                "10 Bazaar Street",
                null,
                "Pollachi",
                "Tamil Nadu",
                "642001",
                "Pollachi, Coimbatore",
                "AB*****34F",
                null,
                status,
                false,
                operational,
                operational,
                operational,
                commissionRate,
                null,
                null,
                Instant.now(),
                Instant.now(),
                null,
                Instant.now(),
                Instant.now(),
                false,
                List.of(),
                List.of()
        );
    }
}
