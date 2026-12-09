package com.ecommerce.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.dto.AuthResponse;
import com.ecommerce.dto.UserResponse;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.security.JwtAuthenticationFilter;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.RestAccessDeniedHandler;
import com.ecommerce.security.RestAuthenticationEntryPoint;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.security.ShopSphereUserDetailsService;
import com.ecommerce.security.TokenRevocationService;
import com.ecommerce.service.AuthService;
import com.ecommerce.service.AuthService.AuthResult;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AuthController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @Test
    void registerReturns201SetsHttpOnlyCookieAndExcludesPasswordHash() throws Exception {
        UserResponse userDto = new UserResponse(
                10L, "Ananya Iyer", "ananya@example.com", "+91 9876543210",
                Role.CUSTOMER, true, Instant.parse("2026-12-03T06:00:00Z")
        );
        when(authService.register(any())).thenReturn(
                new AuthResult(new AuthResponse(userDto, true, "Registration successful.", 86400), "signed.jwt.token")
        );

        String payload = """
                {
                  "fullName": "Ananya Iyer",
                  "email": "ananya@example.com",
                  "phone": "+91 9876543210",
                  "password": "StrongPassword123"
                }
                """;

        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("shopsphere_auth=")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.user.email").value("ananya@example.com"))
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.user.password").doesNotExist());
    }

    @Test
    void registerReturns409OnDuplicateEmailAnd400OnInvalidFields() throws Exception {
        when(authService.register(any()))
                .thenThrow(new DuplicateResourceException("An account with this email address already exists."));

        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Ananya Iyer",
                                  "email": "existing@example.com",
                                  "password": "StrongPassword123"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "A",
                                  "email": "not-an-email",
                                  "password": "short"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.fullName").exists())
                .andExpect(jsonPath("$.validationErrors.email").exists())
                .andExpect(jsonPath("$.validationErrors.password").exists());
    }

    @Test
    void loginReturns200WithCookieOnValidCredentialsAnd401OnBadCredentials() throws Exception {
        UserResponse userDto = new UserResponse(
                10L, "Ananya Iyer", "ananya@example.com", null,
                Role.CUSTOMER, true, Instant.parse("2026-12-03T06:00:00Z")
        );
        when(authService.login(any())).thenReturn(
                new AuthResult(new AuthResponse(userDto, true, "Login successful.", 86400), "jwt.login.token")
        );

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "email": "ananya@example.com", "password": "StrongPassword123" }
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("shopsphere_auth=")))
                .andExpect(jsonPath("$.user.email").value("ananya@example.com"));

        when(authService.login(any())).thenThrow(new BadCredentialsException("Invalid email or password."));

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "email": "ananya@example.com", "password": "WrongPassword" }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void logoutClearsSessionCookieAndMeRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        User user = new User();
        user.setId(10L);
        user.setFullName("Ananya Iyer");
        user.setEmail("ananya@example.com");
        user.setRole(Role.CUSTOMER);
        user.setActive(true);
        ShopSphereUserDetails principal = new ShopSphereUserDetails(user);

        mockMvc.perform(get("/api/auth/me").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.fullName").value("Ananya Iyer"))
                .andExpect(jsonPath("$.email").value("ananya@example.com"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.active").value(true));

        verify(authService, never()).getCurrentUser(anyString());

        User disabledUser = new User();
        disabledUser.setId(11L);
        disabledUser.setFullName("Inactive User");
        disabledUser.setEmail("inactive@example.com");
        disabledUser.setRole(Role.CUSTOMER);
        disabledUser.setActive(false);

        mockMvc.perform(get("/api/auth/me").with(user(new ShopSphereUserDetails(disabledUser))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }
}
