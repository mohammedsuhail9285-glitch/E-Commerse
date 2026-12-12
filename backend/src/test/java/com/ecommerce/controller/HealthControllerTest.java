package com.ecommerce.controller;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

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

    @Autowired
    private JsonMapper jsonMapper;

    @MockitoBean
    private HealthService healthService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @Test
    void liveAndReadyEndpointsExposeSeparateProcessAndDatabaseStates() throws Exception {
        HealthResponse live = new HealthResponse(
                "UP",
                "ecommerce-backend",
                "Backend process is alive.",
                Instant.parse("2026-12-02T04:00:00Z"),
                null
        );
        HealthResponse ready = new HealthResponse(
                "UP",
                "ecommerce-backend",
                "Backend API is running and database is operational.",
                Instant.parse("2026-12-02T04:00:00Z"),
                new DatabaseHealth("UP")
        );
        HealthResponse degraded = new HealthResponse(
                "DEGRADED",
                "ecommerce-backend",
                "Backend API is running, but the database is currently unreachable.",
                Instant.parse("2026-12-02T04:00:00Z"),
                new DatabaseHealth("DOWN")
        );

        when(healthService.checkLiveness()).thenReturn(live);
        when(healthService.checkHealth()).thenReturn(ready);

        mockMvc.perform(get("/api/health/live"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database").doesNotExist());
        mockMvc.perform(get("/api/health/ready"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.database.status").value("UP"));

        when(healthService.checkHealth()).thenReturn(degraded);
        mockMvc.perform(get("/api/health/ready"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.database.status").value("DOWN"));
    }

    @Test
    void getHealthReturnsOnlySafeOperationalFieldsWhenConnected() throws Exception {
        HealthResponse response = new HealthResponse(
                "UP",
                "ecommerce-backend",
                "Backend API is running and database is operational.",
                Instant.parse("2026-12-02T04:00:00Z"),
                new DatabaseHealth("UP")
        );
        when(healthService.checkHealth()).thenReturn(response);

        MvcResult result = mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("ecommerce-backend"))
                .andExpect(jsonPath("$.message").value("Backend API is running and database is operational."))
                .andExpect(jsonPath("$.database.status").value("UP"))
                .andExpect(jsonPath("$.database.databaseProduct").doesNotExist())
                .andExpect(jsonPath("$.database.databaseVersion").doesNotExist())
                .andExpect(jsonPath("$.database.databaseName").doesNotExist())
                .andExpect(jsonPath("$.database.url").doesNotExist())
                .andExpect(jsonPath("$.database.error").doesNotExist())
                .andReturn();

        JsonNode root = jsonMapper.readTree(result.getResponse().getContentAsString());
        assertThat(root.propertyNames()).containsExactlyInAnyOrder("status", "service", "message", "timestamp", "database");
        assertThat(root.get("database").propertyNames()).containsExactly("status");
    }

    @Test
    void getHealthReturnsDegradedWithoutExposingInternalDetailsWhenDatabaseIsDown() throws Exception {
        HealthResponse response = new HealthResponse(
                "DEGRADED",
                "ecommerce-backend",
                "Backend API is running, but the database is currently unreachable.",
                Instant.parse("2026-12-02T04:00:00Z"),
                new DatabaseHealth("DOWN")
        );
        when(healthService.checkHealth()).thenReturn(response);

        MvcResult result = mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEGRADED"))
                .andExpect(jsonPath("$.service").value("ecommerce-backend"))
                .andExpect(jsonPath("$.database.status").value("DOWN"))
                .andExpect(jsonPath("$.database.databaseProduct").doesNotExist())
                .andExpect(jsonPath("$.database.databaseVersion").doesNotExist())
                .andExpect(jsonPath("$.database.databaseName").doesNotExist())
                .andExpect(jsonPath("$.database.url").doesNotExist())
                .andExpect(jsonPath("$.database.error").doesNotExist())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain("jdbc:", "PostgreSQL", "Connection refused", "neondb", "localhost");
    }
}
