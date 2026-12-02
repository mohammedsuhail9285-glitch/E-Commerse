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
     * Represents PostgreSQL database connectivity details.
     */
    public record DatabaseHealth(
            String status,
            String databaseProduct,
            String databaseVersion,
            String databaseName,
            String url,
            String error
    ) {
    }
}
