package com.ecommerce.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.controller.HealthController;
import com.ecommerce.security.JwtAuthenticationFilter;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.RestAccessDeniedHandler;
import com.ecommerce.security.RestAuthenticationEntryPoint;
import com.ecommerce.security.ShopSphereUserDetailsService;
import com.ecommerce.security.TokenRevocationService;
import com.ecommerce.service.HealthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(HealthController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
@org.springframework.test.context.ContextConfiguration(classes = com.ecommerce.EcommerceApplication.class)
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HealthService healthService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @Test
    void returns404JsonForUnknownPermittedRouteAnd405ForUnsupportedMethod() throws Exception {
        mockMvc.perform(get("/api/products/nonexistent/route"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("The requested endpoint was not found."))
                .andExpect(jsonPath("$.path").value("/api/products/nonexistent/route"));

        mockMvc.perform(post("/api/health"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.message").value("HTTP method 'POST' is not supported for this endpoint."))
                .andExpect(jsonPath("$.path").value("/api/health"));
    }

    @Test
    void returns400JsonForMissingRequiredRequestParameter() throws Exception {
        MockMvc standaloneMvc = MockMvcBuilders.standaloneSetup(new MissingParamProbeController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        standaloneMvc.perform(get("/api/probe"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Required parameter 'requiredParam' is missing."))
                .andExpect(jsonPath("$.path").value("/api/probe"));
    }

    @RestController
    static class MissingParamProbeController {
        @GetMapping("/api/probe")
        String probe(@RequestParam String requiredParam) {
            return requiredParam;
        }
    }
}
