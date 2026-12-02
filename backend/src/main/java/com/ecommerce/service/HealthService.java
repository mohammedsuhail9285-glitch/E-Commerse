package com.ecommerce.service;

import com.ecommerce.dto.HealthResponse;
import com.ecommerce.dto.HealthResponse.DatabaseHealth;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Verifies live backend and PostgreSQL database connectivity.
 */
@Service
public class HealthService {

    private static final Pattern CREDENTIAL_IN_URI_PATTERN = Pattern.compile("(://)([^/\\s]+)@");
    private static final Pattern PASSWORD_KEY_VALUE_PATTERN =
            Pattern.compile("(?i)(password\\s*[=:]\\s*)([^\\s;&,]+)");

    private final DataSource dataSource;
    private final String sanitizedJdbcUrl;
    private final String fallbackDatabaseName;

    public HealthService(
            DataSource dataSource,
            @Value("${spring.datasource.url:}") String configuredJdbcUrl
    ) {
        this.dataSource = dataSource;
        this.sanitizedJdbcUrl = sanitizeJdbcUrl(configuredJdbcUrl);
        this.fallbackDatabaseName = extractDatabaseName(this.sanitizedJdbcUrl);
    }

    /**
     * Executes a live PostgreSQL validation query and builds a structured health summary.
     */
    public HealthResponse checkHealth() {
        DatabaseHealth dbHealth = probeDatabase();
        boolean dbUp = "UP".equals(dbHealth.status());

        return new HealthResponse(
                dbUp ? "UP" : "DEGRADED",
                "ecommerce-backend",
                dbUp
                        ? "Backend API is running and connected to PostgreSQL."
                        : "Backend API is running, but PostgreSQL is currently unreachable.",
                Instant.now(),
                dbHealth
        );
    }

    private DatabaseHealth probeDatabase() {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT 1, current_database()");
             ResultSet resultSet = statement.executeQuery()) {

            if (resultSet.next() && resultSet.getInt(1) == 1) {
                DatabaseMetaData metaData = connection.getMetaData();
                String databaseName = resultSet.getString(2);
                if (databaseName == null || databaseName.isBlank()) {
                    databaseName = connection.getCatalog();
                }
                if (databaseName == null || databaseName.isBlank()) {
                    databaseName = fallbackDatabaseName;
                }
                String safeUrl = sanitizeJdbcUrl(metaData.getURL());
                if ("not-configured".equals(safeUrl)) {
                    safeUrl = sanitizedJdbcUrl;
                }

                return new DatabaseHealth(
                        "UP",
                        metaData.getDatabaseProductName(),
                        metaData.getDatabaseProductVersion(),
                        databaseName,
                        safeUrl,
                        null
                );
            }

            return new DatabaseHealth(
                    "DOWN",
                    "PostgreSQL",
                    null,
                    fallbackDatabaseName,
                    sanitizedJdbcUrl,
                    "Validation query SELECT 1 returned an unexpected result."
            );
        } catch (SQLException ex) {
            return new DatabaseHealth(
                    "DOWN",
                    "PostgreSQL",
                    null,
                    fallbackDatabaseName,
                    sanitizedJdbcUrl,
                    maskSensitiveData(extractRootMessage(ex))
            );
        }
    }

    static String sanitizeJdbcUrl(String url) {
        if (url == null || url.isBlank()) {
            return "not-configured";
        }
        String trimmed = url.trim();
        int queryIdx = trimmed.indexOf('?');
        String withoutQuery = queryIdx >= 0 ? trimmed.substring(0, queryIdx) : trimmed;
        return CREDENTIAL_IN_URI_PATTERN.matcher(withoutQuery).replaceAll("$1");
    }

    static String extractDatabaseName(String sanitizedJdbcUrl) {
        if (sanitizedJdbcUrl == null || sanitizedJdbcUrl.isBlank() || "not-configured".equals(sanitizedJdbcUrl)) {
            return null;
        }
        int schemeIdx = sanitizedJdbcUrl.indexOf("://");
        String afterScheme = schemeIdx >= 0 ? sanitizedJdbcUrl.substring(schemeIdx + 3) : sanitizedJdbcUrl;
        int slashIdx = afterScheme.indexOf('/');
        if (slashIdx < 0 || slashIdx == afterScheme.length() - 1) {
            return null;
        }
        return afterScheme.substring(slashIdx + 1);
    }

    private static String extractRootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return (message == null || message.isBlank()) ? current.getClass().getSimpleName() : message;
    }

    private static String maskSensitiveData(String text) {
        if (text == null) {
            return null;
        }
        String maskedUri = CREDENTIAL_IN_URI_PATTERN.matcher(text).replaceAll("$1***@");
        return PASSWORD_KEY_VALUE_PATTERN.matcher(maskedUri).replaceAll("$1***");
    }
}
