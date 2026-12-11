package com.ecommerce.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.controller.AdminController;
import com.ecommerce.controller.AuthController;
import com.ecommerce.dto.AdminDashboardStatsResponse;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.service.AdminDashboardService;
import com.ecommerce.service.AdminOrderService;
import com.ecommerce.service.AuthService;
import com.ecommerce.service.CodCollectionService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@WebMvcTest({AuthController.class, AdminController.class})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        ShopSphereUserDetailsService.class,
        AuthService.class
})
@TestPropertySource(properties = {
        "app.security.jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef",
        "app.security.jwt.cookie-secure=true",
        "app.security.jwt.cookie-same-site=None",
        "app.security.jwt.require-persistent-secret=true"
})
@org.springframework.test.context.ContextConfiguration(classes = com.ecommerce.EcommerceApplication.class)
class AdminPasswordChangeSecurityTest {

    private static final String TEST_SECRET = "0123456789abcdef0123456789abcdef0123456789abcdef";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JsonMapper jsonMapper;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private AdminDashboardService adminDashboardService;

    @MockitoBean
    private AdminOrderService adminOrderService;

    @MockitoBean
    private CodCollectionService codCollectionService;

    private AtomicReference<User> storedAdmin;

    @BeforeEach
    void setUpAdminStore() {
        User admin = new User();
        admin.setId(1L);
        admin.setFullName("ShopSphere Administrator");
        admin.setEmail("admin@example.com");
        admin.setPasswordHash(passwordEncoder.encode("InitialAdmin#2026"));
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        admin.setTokenVersion(0L);
        admin.setCreatedAt(Instant.now());

        storedAdmin = new AtomicReference<>(admin);

        when(userRepository.findByEmailIgnoreCase("admin@example.com"))
                .thenAnswer(invocation -> Optional.of(storedAdmin.get()));
        when(userRepository.saveAndFlush(any(User.class)))
                .thenAnswer(invocation -> {
                    User saved = invocation.getArgument(0);
                    storedAdmin.set(saved);
                    return saved;
                });
        when(adminDashboardService.getDashboardStats()).thenReturn(
                new AdminDashboardStatsResponse(
                        0, BigDecimal.ZERO, 0, 8, 8, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0
                )
        );
    }

    @Test
    void passwordRotationInvalidatesAllExistingSessionsAndBlocksOldPasswordAcrossLogins() throws Exception {
        CsrfBundle csrf = fetchCsrfBundle();

        // Issue two separate admin sessions before password change (session 1 and session 2)
        Cookie session1Cookie = loginAndExtractCookie("admin@example.com", "InitialAdmin#2026", csrf);
        Cookie session2Cookie = loginAndExtractCookie("admin@example.com", "InitialAdmin#2026", csrf);

        // Legacy JWT missing token version ("tv") claim must be rejected fail-closed
        String legacyTokenWithoutVersion = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject("admin@example.com")
                .claim("uid", 1L)
                .claim("role", "ADMIN")
                .issuedAt(new Date())
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
        mockMvc.perform(get("/api/admin/dashboard/stats")
                        .cookie(new Cookie(jwtService.getCookieName(), legacyTokenWithoutVersion)))
                .andExpect(status().isUnauthorized());

        // Both active sessions work prior to password change
        mockMvc.perform(get("/api/admin/dashboard/stats").cookie(session1Cookie))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/dashboard/stats").cookie(session2Cookie))
                .andExpect(status().isOk());

        // Change password using session 1
        CsrfBundle changeCsrf = fetchCsrfBundle();
        mockMvc.perform(post("/api/admin/account/change-password")
                        .cookie(session1Cookie, changeCsrf.cookie())
                        .header(changeCsrf.headerName(), changeCsrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "InitialAdmin#2026",
                                  "newPassword": "RotatedAdmin!2026",
                                  "confirmPassword": "RotatedAdmin!2026"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reauthenticationRequired").value(true));

        assertThat(storedAdmin.get().getTokenVersion()).isEqualTo(1L);

        // Both previously issued tokens (session 1 AND separate session 2) are now rejected
        mockMvc.perform(get("/api/admin/dashboard/stats").cookie(session1Cookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/dashboard/stats").cookie(session2Cookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").cookie(session2Cookie))
                .andExpect(status().isUnauthorized());

        // Old password no longer works
        CsrfBundle reloginCsrf = fetchCsrfBundle();
        mockMvc.perform(post("/api/auth/login")
                        .cookie(reloginCsrf.cookie())
                        .header(reloginCsrf.headerName(), reloginCsrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "email": "admin@example.com", "password": "InitialAdmin#2026" }
                                """))
                .andExpect(status().isUnauthorized());

        // New password works and issues a fresh session cookie matching tokenVersion=1
        Cookie rotatedSessionCookie = loginAndExtractCookie("admin@example.com", "RotatedAdmin!2026", reloginCsrf);
        mockMvc.perform(get("/api/admin/dashboard/stats").cookie(rotatedSessionCookie))
                .andExpect(status().isOk());
    }

    private Cookie loginAndExtractCookie(String email, String password, CsrfBundle csrf) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .cookie(csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\":\"%s\",\"password\":\"%s\"}", email, password)))
                .andExpect(status().isOk())
                .andReturn();

        Cookie cookie = result.getResponse().getCookie(jwtService.getCookieName());
        assertThat(cookie).isNotNull();
        return cookie;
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

    private record CsrfBundle(Cookie cookie, String headerName, String token) {
    }
}
