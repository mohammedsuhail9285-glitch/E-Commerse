package com.ecommerce.config;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

final class CorsOriginValidator {

    private CorsOriginValidator() {
    }

    static List<String> parse(String allowedOriginsCsv, boolean productionProfile) {
        if (allowedOriginsCsv == null || allowedOriginsCsv.isBlank()) {
            throw new IllegalArgumentException("CORS allowed origins must contain at least one explicit origin.");
        }

        List<String> origins = Arrays.stream(allowedOriginsCsv.split(",", -1))
                .map(String::trim)
                .toList();
        if (origins.stream().anyMatch(String::isEmpty)) {
            throw new IllegalArgumentException("CORS allowed origins must not contain empty entries.");
        }

        origins.forEach(origin -> validateOrigin(origin, productionProfile));
        return origins;
    }

    private static void validateOrigin(String origin, boolean productionProfile) {
        if (origin.contains("*")) {
            throw new IllegalArgumentException(
                    "CORS allowed origins must be explicit origins without '*' when credentials are enabled."
            );
        }

        URI uri;
        try {
            uri = URI.create(origin);
        } catch (IllegalArgumentException ex) {
            throw invalidOrigin();
        }

        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || host == null || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null || uri.getRawFragment() != null
                || (uri.getRawPath() != null && !uri.getRawPath().isEmpty())
                || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
            throw invalidOrigin();
        }

        if (productionProfile && (!"https".equalsIgnoreCase(scheme) || isLocalHost(host))) {
            throw new IllegalArgumentException(
                    "Production CORS origins must use HTTPS and must not reference localhost or loopback addresses."
            );
        }
    }

    private static IllegalArgumentException invalidOrigin() {
        return new IllegalArgumentException(
                "Each CORS allowed origin must be an HTTP(S) origin without a path, credentials, query, or fragment."
        );
    }

    static boolean isLocalHost(String host) {
        String normalized = host.toLowerCase(Locale.ROOT);
        return normalized.equals("localhost")
                || normalized.endsWith(".localhost")
                || normalized.equals("::1")
                || normalized.equals("[::1]")
                || normalized.equals("0.0.0.0")
                || normalized.matches("127(?:\\.\\d{1,3}){3}");
    }
}
