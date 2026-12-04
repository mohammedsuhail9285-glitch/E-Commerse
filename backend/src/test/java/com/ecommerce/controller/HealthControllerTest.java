package com.ecommerce.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.dto.HealthResponse;
import com.ecommerce.dto.HealthResponse.DatabaseHealth;
import com.ecommerce.security.JwtAuthenticationFilter;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.RestAccessDeniedHandler;
import com.ecommerce.security.RestAuthenticationEntryPoint;
import com.ecommerce.security.ShopSphereUserDetailsService;
import com.ecommerce.security.TokenRevocationService;
import com.ecommerce.service.HealthService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(HealthController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HealthService healthService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @Test
    void getHealthReturnsUpWhenPostgreSqlIsConnected() throws Exception {
        HealthResponse response = new HealthResponse(
                "UP",
                "ecommerce-backend",
                "Backend API is running and connected to PostgreSQL.",
                Instant.parse("2026-12-02T04:00:00Z"),
                new DatabaseHealth(
                        "UP",
                        "PostgreSQL",
                        "19.0",
                        "ecommerce_db",
                        "jdbc:postgresql://localhost:5432/ecommerce_db",
                        null
                )
        );
        when(healthService.checkHealth()).thenReturn(response);

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("ecommerce-backend"))
                .andExpect(jsonPath("$.database.status").value("UP"))
                .andExpect(jsonPath("$.database.databaseProduct").value("PostgreSQL"))
                .andExpect(jsonPath("$.database.databaseVersion").value("19.0"))
                .andExpect(jsonPath("$.database.databaseName").value("ecommerce_db"))
                .andExpect(jsonPath("$.database.url").value("jdbc:postgresql://localhost:5432/ecommerce_db"));
    }

    @Test
    void getHealthReturnsDegradedWhenPostgreSqlIsDown() throws Exception {
        HealthResponse response = new HealthResponse(
                "DEGRADED",
                "ecommerce-backend",
                "Backend API is running, but PostgreSQL is currently unreachable.",
                Instant.parse("2026-12-02T04:00:00Z"),
                new DatabaseHealth(
                        "DOWN",
                        "PostgreSQL",
                        null,
                        "ecommerce_db",
                        "jdbc:postgresql://localhost:5432/ecommerce_db",
                        "Connection refused"
                )
        );
        when(healthService.checkHealth()).thenReturn(response);

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEGRADED"))
                .andExpect(jsonPath("$.database.status").value("DOWN"))
                .andExpect(jsonPath("$.database.databaseProduct").value("PostgreSQL"))
                .andExpect(jsonPath("$.database.databaseName").value("ecommerce_db"))
                .andExpect(jsonPath("$.database.error").value("Connection refused"));
    }
}
