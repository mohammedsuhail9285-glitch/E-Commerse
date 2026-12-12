package com.ecommerce.config;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Profiles;

public class ProductionConfigurationEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final Set<String> INCOMPATIBLE_PROFILES = Set.of("dev", "staging", "test");

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        validateProductionConfiguration(environment);
    }

    void validateProductionConfiguration(ConfigurableEnvironment environment) {
        if (!environment.acceptsProfiles(Profiles.of("prod", "production"))) {
            return;
        }

        Set<String> activeProfiles = Arrays.stream(environment.getActiveProfiles())
                .map(profile -> profile.toLowerCase(Locale.ROOT))
                .collect(java.util.stream.Collectors.toSet());
        if (activeProfiles.stream().anyMatch(INCOMPATIBLE_PROFILES::contains)) {
            throw new IllegalStateException(
                    "Production profiles cannot be combined with dev, staging, or test profiles."
            );
        }

        String databaseUrl = requiredProperty(environment, "DB_URL");
        requiredProperty(environment, "DB_USERNAME");
        requiredProperty(environment, "DB_PASSWORD");
        String jwtSecret = requiredProperty(environment, "JWT_SECRET");
        if (jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 bytes (256 bits) in production.");
        }
        String allowedOrigins = requiredProperty(environment, "CORS_ALLOWED_ORIGINS");

        validateProductionDatabaseUrl(databaseUrl);
        CorsOriginValidator.parse(allowedOrigins, true);
    }

    private static String requiredProperty(ConfigurableEnvironment environment, String name) {
        String value = environment.getProperty(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must be explicitly configured for production.");
        }
        return value.trim();
    }

    private static void validateProductionDatabaseUrl(String jdbcUrl) {
        if (!jdbcUrl.regionMatches(true, 0, "jdbc:postgresql://", 0, "jdbc:postgresql://".length())) {
            throw new IllegalStateException("DB_URL must be a PostgreSQL JDBC URL in production.");
        }

        URI uri;
        try {
            uri = new URI(jdbcUrl.substring("jdbc:".length()));
        } catch (URISyntaxException ex) {
            throw new IllegalStateException("DB_URL must be a valid PostgreSQL JDBC URL in production.");
        }

        String host = uri.getHost();
        String database = uri.getPath();
        if (host == null || host.isBlank() || database == null || database.length() < 2
                || database.substring(1).contains("/") || uri.getRawUserInfo() != null
                || containsCredentialQueryParameter(uri.getRawQuery())) {
            throw new IllegalStateException(
                    "DB_URL must identify a database without embedded credentials in production."
            );
        }
        if (CorsOriginValidator.isLocalHost(host)
                || "ecommerce_db".equalsIgnoreCase(database.substring(1))) {
            throw new IllegalStateException(
                    "Production DB_URL must not reference a local host or the ecommerce_db development database."
            );
        }
    }

    private static boolean containsCredentialQueryParameter(String query) {
        if (query == null || query.isBlank()) {
            return false;
        }
        return Arrays.stream(query.split("&"))
                .map(parameter -> parameter.split("=", 2)[0].toLowerCase(Locale.ROOT))
                .anyMatch(Set.of("user", "password", "sslpassword")::contains);
    }
}
