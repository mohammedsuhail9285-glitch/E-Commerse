package com.ecommerce.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.controller.AdminController;
import com.ecommerce.controller.AuthController;
import com.ecommerce.controller.HealthController;
import com.ecommerce.controller.OrderController;
import com.ecommerce.dto.HealthResponse;
import com.ecommerce.dto.HealthResponse.DatabaseHealth;
import com.ecommerce.service.AdminDashboardService;
import com.ecommerce.service.AdminOrderService;
import com.ecommerce.service.AuthService;
import com.ecommerce.service.CodCollectionService;
import com.ecommerce.service.HealthService;
import com.ecommerce.service.OrderService;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.cors.CorsConfigurationSource;

@WebMvcTest({
        HealthController.class,
        AuthController.class,
        OrderController.class,
        AdminController.class
})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
@TestPropertySource(properties = {
        "app.cors.allowed-origins=https://shopsphere.pages.dev,http://localhost:5173,http://localhost:5174",
        "app.security.jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef"
})
@org.springframework.test.context.ContextConfiguration(classes = com.ecommerce.EcommerceApplication.class)
class CorsConfigurationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext applicationContext;

    @MockitoBean
    private HealthService healthService;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private AdminDashboardService adminDashboardService;

    @MockitoBean
    private AdminOrderService adminOrderService;

    @MockitoBean
    private CodCollectionService codCollectionService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @Test
    void registersSingleAuthoritativeCorsConfigurationSourceWithoutRedundantCorsConfig() {
        Map<String, CorsConfigurationSource> beans =
                applicationContext.getBeansOfType(CorsConfigurationSource.class);
        assertThat(beans).containsKey("corsConfigurationSource");

        assertThatThrownBy(() -> Class.forName("com.ecommerce.config.CorsConfig"))
                .isInstanceOf(ClassNotFoundException.class);
    }

    @Test
    void allowsPreflightForLocalhostAndProductionCloudflareOriginsWithCredentials() throws Exception {
        for (String allowedOrigin : new String[]{
                "http://localhost:5173",
                "http://localhost:5174",
                "https://shopsphere.pages.dev"
        }) {
            mockMvc.perform(options("/api/orders")
                            .header(HttpHeaders.ORIGIN, allowedOrigin)
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Content-Type, X-XSRF-TOKEN"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, allowedOrigin))
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"))
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, containsString("POST")))
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, containsString("PATCH")))
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, containsString("DELETE")));
        }
    }

    @Test
    void allowsCredentialedRequestsFromProductionOriginWithoutWildcardOriginHeader() throws Exception {
        when(healthService.checkHealth()).thenReturn(new HealthResponse(
                "UP",
                "ecommerce-backend",
                "Backend API is running and database is operational.",
                Instant.now(),
                new DatabaseHealth("UP")
        ));

        mockMvc.perform(get("/api/health")
                        .header(HttpHeaders.ORIGIN, "https://shopsphere.pages.dev"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://shopsphere.pages.dev"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));

        mockMvc.perform(get("/api/auth/csrf")
                        .header(HttpHeaders.ORIGIN, "https://shopsphere.pages.dev"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://shopsphere.pages.dev"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    void rejectsUntrustedOriginPreflightWithoutCorsAllowOriginHeader() throws Exception {
        mockMvc.perform(options("/api/orders")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    @SuppressWarnings("unchecked")
    void rejectsWildcardOriginConfigurationWhenCredentialsAreEnabled() {
        assertThatThrownBy(() -> new SecurityConfig(
                mock(JwtAuthenticationFilter.class),
                mock(JwtService.class),
                mock(RestAuthenticationEntryPoint.class),
                mock(RestAccessDeniedHandler.class),
                mock(ObjectProvider.class),
                mock(ObjectProvider.class),
                "https://shopsphere.pages.dev,*",
                new MockEnvironment()
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("explicit origins without '*'");
    }

    @Test
    @SuppressWarnings("unchecked")
    void productionCorsRejectsInsecureLocalAndNonOriginValues() {
        MockEnvironment productionEnvironment = new MockEnvironment();
        productionEnvironment.setActiveProfiles("prod");

        assertThatThrownBy(() -> new SecurityConfig(
                mock(JwtAuthenticationFilter.class),
                mock(JwtService.class),
                mock(RestAuthenticationEntryPoint.class),
                mock(RestAccessDeniedHandler.class),
                mock(ObjectProvider.class),
                mock(ObjectProvider.class),
                "http://shopsphere.example",
                productionEnvironment
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must use HTTPS");

        assertThatThrownBy(() -> new SecurityConfig(
                mock(JwtAuthenticationFilter.class),
                mock(JwtService.class),
                mock(RestAuthenticationEntryPoint.class),
                mock(RestAccessDeniedHandler.class),
                mock(ObjectProvider.class),
                mock(ObjectProvider.class),
                "https://localhost",
                productionEnvironment
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("localhost or loopback");

        assertThatThrownBy(() -> new SecurityConfig(
                mock(JwtAuthenticationFilter.class),
                mock(JwtService.class),
                mock(RestAuthenticationEntryPoint.class),
                mock(RestAccessDeniedHandler.class),
                mock(ObjectProvider.class),
                mock(ObjectProvider.class),
                "https://shopsphere.example/path",
                productionEnvironment
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("without a path");
    }

    @Test
    @SuppressWarnings("unchecked")
    void rejectsEmptyOrMalformedAllowedOrigins() {
        for (String origins : new String[]{"", "https://shopsphere.example,", "https://user@shopsphere.example"}) {
            assertThatThrownBy(() -> new SecurityConfig(
                    mock(JwtAuthenticationFilter.class),
                    mock(JwtService.class),
                    mock(RestAuthenticationEntryPoint.class),
                    mock(RestAccessDeniedHandler.class),
                    mock(ObjectProvider.class),
                    mock(ObjectProvider.class),
                    origins,
                    new MockEnvironment()
            ))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
