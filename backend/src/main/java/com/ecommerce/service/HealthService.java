package com.ecommerce.service;

import com.ecommerce.dto.HealthResponse;
import com.ecommerce.dto.HealthResponse.DatabaseHealth;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Verifies live backend and database connectivity without exposing internal details publicly.
 */
@Service
public class HealthService {

    private static final Logger log = LoggerFactory.getLogger(HealthService.class);
    private static final Pattern CREDENTIAL_IN_URI_PATTERN = Pattern.compile("(://)([^/\\s]+)@");
    private static final Pattern PASSWORD_KEY_VALUE_PATTERN =
            Pattern.compile("(?i)(password\\s*[=:]\\s*)([^\\s;&,]+)");

    private final DataSource dataSource;

    public HealthService(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * Executes a lightweight validation query and returns only safe operational status fields.
     */
    public HealthResponse checkHealth() {
        DatabaseHealth dbHealth = probeDatabase();
        boolean dbUp = "UP".equals(dbHealth.status());

        return new HealthResponse(
                dbUp ? "UP" : "DEGRADED",
                "ecommerce-backend",
                dbUp
                        ? "Backend API is running and database is operational."
                        : "Backend API is running, but the database is currently unreachable.",
                Instant.now(),
                dbHealth
        );
    }

    public HealthResponse checkLiveness() {
        return new HealthResponse(
                "UP",
                "ecommerce-backend",
                "Backend process is alive.",
                Instant.now(),
                null
        );
    }

    private DatabaseHealth probeDatabase() {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT 1");
             ResultSet resultSet = statement.executeQuery()) {

            if (resultSet.next() && resultSet.getInt(1) == 1) {
                return new DatabaseHealth("UP");
            }

            log.warn("Database health validation query SELECT 1 returned an unexpected result.");
            return new DatabaseHealth("DOWN");
        } catch (SQLException ex) {
            log.warn("Database health check failed: {}", maskSensitiveData(extractRootMessage(ex)));
            return new DatabaseHealth("DOWN");
        }
    }

    private static String extractRootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return (message == null || message.isBlank()) ? current.getClass().getSimpleName() : message;
    }

    static String maskSensitiveData(String text) {
        if (text == null) {
            return null;
        }
        String maskedUri = CREDENTIAL_IN_URI_PATTERN.matcher(text).replaceAll("$1***@");
        return PASSWORD_KEY_VALUE_PATTERN.matcher(maskedUri).replaceAll("$1***");
    }
}
