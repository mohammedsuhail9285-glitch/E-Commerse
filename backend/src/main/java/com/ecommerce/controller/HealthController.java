package com.ecommerce.controller;

import com.ecommerce.dto.HealthResponse;
import com.ecommerce.service.HealthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes initial Phase 1 health-check endpoints.
 */
@RestController
@RequestMapping("/api/health")
public class HealthController {

    private final HealthService healthService;

    public HealthController(HealthService healthService) {
        this.healthService = healthService;
    }

    @GetMapping
    public ResponseEntity<HealthResponse> getHealth() {
        return ResponseEntity.ok(healthService.checkHealth());
    }

    @GetMapping("/live")
    public ResponseEntity<HealthResponse> getLiveness() {
        return ResponseEntity.ok(healthService.checkLiveness());
    }

    @GetMapping("/ready")
    public ResponseEntity<HealthResponse> getReadiness() {
        HealthResponse response = healthService.checkHealth();
        if ("UP".equals(response.status())) {
            return ResponseEntity.ok(response);
        }
        return ResponseEntity.status(503).body(response);
    }
}
