package com.ecommerce.dto;

import java.time.Instant;

/**
 * Response payload for the backend and database health check endpoint.
 */
public record HealthResponse(
        String status,
        String service,
        String message,
        Instant timestamp,
        DatabaseHealth database
) {
    /**
     * Represents sanitized database operational connectivity status for public health checks.
     */
    public record DatabaseHealth(
            String status
    ) {
    }
}
