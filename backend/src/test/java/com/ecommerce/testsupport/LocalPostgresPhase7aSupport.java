package com.ecommerce.testsupport;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;
import java.util.regex.Pattern;

public final class LocalPostgresPhase7aSupport {
    public static final String TEST_DATABASE = "shopsphere_phase7a_test";
    private static final Pattern LOCAL_PHASE7A_URL = Pattern.compile(
            "^jdbc:postgresql://(localhost|127\\.0\\.0\\.1)(:[0-9]+)?/"
                    + TEST_DATABASE
                    + "(?:\\?.*)?$",
            Pattern.CASE_INSENSITIVE
    );

    private LocalPostgresPhase7aSupport() {
    }

    public static String requiredUrl() {
        String url = System.getenv("PHASE7A_TEST_DB_URL");
        if (url == null || url.isBlank()) {
            throw new IllegalStateException(
                    "Set PHASE7A_TEST_DB_URL to a loopback URL for the isolated "
                            + TEST_DATABASE
                            + " PostgreSQL database."
            );
        }
        String normalized = url.trim();
        if (!LOCAL_PHASE7A_URL.matcher(normalized).matches()) {
            throw new IllegalStateException(
                    "Phase 7A PostgreSQL tests refuse non-loopback or non-dedicated database URLs."
            );
        }
        return normalized;
    }

    public static String requiredUsername() {
        String username = System.getenv("PHASE7A_TEST_DB_USERNAME");
        return username == null || username.isBlank() ? "postgres" : username.trim();
    }

    public static String requiredPassword() {
        String password = System.getenv("PHASE7A_TEST_DB_PASSWORD");
        return password == null ? "" : password;
    }

    public static void resetDedicatedTestSchema() {
        String url = requiredUrl();
        try (Connection connection = java.sql.DriverManager.getConnection(
                url,
                requiredUsername(),
                requiredPassword()
        );
             Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS public CASCADE");
            statement.execute("CREATE SCHEMA public");
            statement.execute("GRANT ALL ON SCHEMA public TO public");
        } catch (SQLException exception) {
            throw new IllegalStateException(
                    "Unable to reset the isolated " + TEST_DATABASE + " PostgreSQL test schema.",
                    exception
            );
        }
    }

    public static boolean isEnabled() {
        String value = System.getenv("PHASE7A_POSTGRES_TESTS");
        return value != null
                && value.trim().toLowerCase(Locale.ROOT).equals("true");
    }
}
