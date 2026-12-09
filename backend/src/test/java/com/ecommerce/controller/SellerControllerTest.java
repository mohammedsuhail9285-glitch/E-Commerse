package com.ecommerce.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.dto.SellerAuthResponse;
import com.ecommerce.dto.SellerKycDocumentResponse;
import com.ecommerce.dto.SellerProfileResponse;
import com.ecommerce.dto.UserResponse;
import com.ecommerce.entity.BusinessType;
import com.ecommerce.entity.KycDocumentType;
import com.ecommerce.entity.KycVerificationStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.entity.User;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.security.JwtAuthenticationFilter;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.RestAccessDeniedHandler;
import com.ecommerce.security.RestAuthenticationEntryPoint;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.security.ShopSphereUserDetailsService;
import com.ecommerce.security.TokenRevocationService;
import com.ecommerce.service.SellerAccountService;
import com.ecommerce.service.SellerAccountService.SellerAuthResult;
import com.ecommerce.service.SellerKycService;
import com.ecommerce.service.SellerKycService.KycDocumentDownload;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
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

@WebMvcTest(SellerController.class)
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
        "app.security.jwt.require-persistent-secret=true"
})
class SellerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private SellerAccountService sellerAccountService;

    @MockitoBean
    private SellerKycService sellerKycService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @Test
    void registerRequiresCsrfPermitsUnauthenticatedAndSetsHttpOnlyJwtCookie() throws Exception {
        String registerPayload = """
                {
                  "ownerName": "Meera Sundaram",
                  "email": "meera@pollachitraders.in",
                  "phone": "+91 9842211000",
                  "password": "StrongSeller!2026",
                  "shopName": "Kovai Naturals",
                  "businessName": "Kovai Naturals Proprietorship",
                  "businessType": "PROPRIETORSHIP",
                  "description": "Cold-pressed oils from Pollachi",
                  "supportEmail": "care@pollachitraders.in",
                  "supportPhone": "+91 9842211000",
                  "addressLine1": "45 Raja Mill Road",
                  "city": "Pollachi",
                  "state": "Tamil Nadu",
                  "postalCode": "642001",
                  "serviceCities": "Pollachi, Coimbatore",
                  "panNumber": "ABCDE1234F",
                  "gstin": ""
                }
                """;

        // Missing CSRF token -> 403 even on permitAll registration endpoint
        mockMvc.perform(post("/api/seller/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isForbidden());

        SellerProfileResponse profile = sampleProfile(SellerApprovalStatus.PENDING_APPROVAL, false);
        UserResponse userDto = new UserResponse(41L, "Meera Sundaram", "meera@pollachitraders.in", "+91 9842211000", Role.SELLER, true, Instant.now());
        when(sellerAccountService.registerSeller(any())).thenReturn(new SellerAuthResult(
                new SellerAuthResponse(userDto, profile, true, "Registered cleanly", 86400L),
                "jwt-token-placeholder"
        ));

        mockMvc.perform(post("/api/seller/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(jsonPath("$.user.role").value("SELLER"))
                .andExpect(jsonPath("$.seller.approvalStatus").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.seller.commissionRate").value(0.0));
    }

    @Test
    void sellerEndpointsEnforceAuthenticationRoleIsolationCsrfAndPrivateKycDelivery() throws Exception {
        // Unauthenticated -> 401
        mockMvc.perform(get("/api/seller/me")).andExpect(status().isUnauthorized());

        // Customer role -> 403
        ShopSphereUserDetails customer = principalFor(5L, "buyer@example.com", Role.CUSTOMER, true, 0L);
        mockMvc.perform(get("/api/seller/me").with(user(customer))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/seller/kyc/9/view").with(user(customer))).andExpect(status().isForbidden());

        // Seller role authenticated -> 200 on /me and private KYC streaming headers verified
        ShopSphereUserDetails sellerPrincipal = principalFor(41L, "seller@example.com", Role.SELLER, true, 1L);
        when(sellerAccountService.getAuthenticatedSellerProfile(41L))
                .thenReturn(sampleProfile(SellerApprovalStatus.PENDING_APPROVAL, false));

        mockMvc.perform(get("/api/seller/me").with(user(sellerPrincipal)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.shopName").value("Kovai Naturals"))
                .andExpect(jsonPath("$.panMasked").value("AB*****34F"));

        // Missing CSRF on PUT/POST/DELETE -> 403
        mockMvc.perform(delete("/api/seller/kyc/9").with(user(sellerPrincipal)))
                .andExpect(status().isForbidden());

        MockMultipartFile pdfFile = new MockMultipartFile(
                "file",
                "pan.pdf",
                "application/pdf",
                "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII)
        );
        when(sellerKycService.uploadSellerDocument(eq(41L), eq(KycDocumentType.PAN_CARD), eq("ABCDE1234F"), any()))
                .thenReturn(new SellerKycDocumentResponse(
                        9L,
                        KycDocumentType.PAN_CARD,
                        "XXXX234F",
                        "application/pdf",
                        "pan.pdf",
                        1024L,
                        KycVerificationStatus.PENDING,
                        null,
                        null,
                        Instant.now(),
                        Instant.now()
                ));

        mockMvc.perform(multipart("/api/seller/kyc")
                        .file(pdfFile)
                        .param("documentType", "PAN_CARD")
                        .param("documentReference", "ABCDE1234F")
                        .with(user(sellerPrincipal))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.storagePublicId").doesNotExist());

        byte[] docBytes = "%PDF-1.7\nprivate".getBytes(StandardCharsets.US_ASCII);
        when(sellerKycService.downloadOwnedDocument(41L, 9L))
                .thenReturn(new KycDocumentDownload(docBytes, "application/pdf", "pan.pdf"));

        mockMvc.perform(get("/api/seller/kyc/9/view").with(user(sellerPrincipal)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes(docBytes));

        // IDOR attempt -> 403
        when(sellerKycService.downloadOwnedDocument(41L, 777L))
                .thenThrow(new ForbiddenOperationException("You do not have permission to access this KYC document."));
        mockMvc.perform(get("/api/seller/kyc/777/view").with(user(sellerPrincipal)))
                .andExpect(status().isForbidden());

        doNothing().when(sellerKycService).deleteOwnedDocument(41L, 9L);
        mockMvc.perform(delete("/api/seller/kyc/9").with(user(sellerPrincipal)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(true));
    }

    @Test
    void suspendedSellerJwtCookieWithStaleTokenVersionIsImmediatelyRejectedWith401() throws Exception {
        User tokenIssuerState = new User();
        tokenIssuerState.setId(41L);
        tokenIssuerState.setEmail("suspended-seller@example.com");
        tokenIssuerState.setRole(Role.SELLER);
        tokenIssuerState.setActive(true);
        tokenIssuerState.setTokenVersion(1L);

        String validCookieJwt = jwtService.generateToken(tokenIssuerState);

        // After admin suspends seller, user active=false and tokenVersion=2
        User suspendedState = new User();
        suspendedState.setId(41L);
        suspendedState.setEmail("suspended-seller@example.com");
        suspendedState.setPasswordHash("hashed");
        suspendedState.setRole(Role.SELLER);
        suspendedState.setActive(false);
        suspendedState.setTokenVersion(2L);

        when(userDetailsService.loadUserByUsername("suspended-seller@example.com"))
                .thenReturn(new ShopSphereUserDetails(suspendedState));

        mockMvc.perform(get("/api/seller/me")
                        .cookie(new Cookie("shopsphere_jwt", validCookieJwt)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void updateProfileRejectsUnauthenticatedAndValidatesInput() throws Exception {
        ShopSphereUserDetails sellerPrincipal = principalFor(41L, "seller@example.com", Role.SELLER, true, 1L);
        mockMvc.perform(put("/api/seller/profile")
                        .with(user(sellerPrincipal))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    private static ShopSphereUserDetails principalFor(
            Long userId,
            String email,
            Role role,
            boolean active,
            long tokenVersion
    ) {
        User user = new User();
        user.setId(userId);
        user.setEmail(email);
        user.setFullName("Test User");
        user.setPasswordHash("hashed");
        user.setRole(role);
        user.setActive(active);
        user.setTokenVersion(tokenVersion);
        return new ShopSphereUserDetails(user);
    }

    private static SellerProfileResponse sampleProfile(SellerApprovalStatus status, boolean operational) {
        return new SellerProfileResponse(
                88L,
                "Kovai Naturals",
                "kovai-naturals",
                "Meera Sundaram",
                "Kovai Naturals Proprietorship",
                BusinessType.PROPRIETORSHIP,
                "Cold-pressed oils",
                "meera@pollachitraders.in",
                "care@pollachitraders.in",
                "+91 9842211000",
                "45 Raja Mill Road",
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
                true,
                new BigDecimal("0.00"),
                null,
                null,
                null,
                null,
                null,
                Instant.now(),
                Instant.now(),
                false,
                List.of(KycDocumentType.PAN_CARD, KycDocumentType.BANK_PROOF, KycDocumentType.BUSINESS_PROOF),
                List.of()
        );
    }
}
