package com.ecommerce.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class ProductionConfigurationEnvironmentPostProcessorTest {

    private final ProductionConfigurationEnvironmentPostProcessor processor =
            new ProductionConfigurationEnvironmentPostProcessor();

    @Test
    void acceptsExplicitProductionConfigurationWithoutConnectingToDatabase() {
        MockEnvironment environment = validProductionEnvironment();

        processor.validateProductionConfiguration(environment);

        assertThat(environment.getProperty("DB_URL"))
                .isEqualTo("jdbc:postgresql://db.example.com:5432/shopsphere?sslmode=require");
    }

    @Test
    void requiresProductionDatabaseCredentialsJwtSecretAndCorsOrigins() {
        MockEnvironment environment = validProductionEnvironment();
        environment.setProperty("DB_PASSWORD", " ");

        assertThatThrownBy(() -> processor.validateProductionConfiguration(environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("DB_PASSWORD must be explicitly configured for production.");
    }

    @Test
    void rejectsDevelopmentDatabaseUrlsAndEmbeddedCredentials() {
        MockEnvironment localDatabase = validProductionEnvironment();
        localDatabase.setProperty("DB_URL", "jdbc:postgresql://localhost:5432/ecommerce_db");
        assertThatThrownBy(() -> processor.validateProductionConfiguration(localDatabase))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("local host");

        MockEnvironment developmentDatabase = validProductionEnvironment();
        developmentDatabase.setProperty("DB_URL", "jdbc:postgresql://db.example.com/ecommerce_db");
        assertThatThrownBy(() -> processor.validateProductionConfiguration(developmentDatabase))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ecommerce_db");

        MockEnvironment embeddedCredentials = validProductionEnvironment();
        embeddedCredentials.setProperty(
                "DB_URL",
                "jdbc:postgresql://user:password@db.example.com/shopsphere"
        );
        assertThatThrownBy(() -> processor.validateProductionConfiguration(embeddedCredentials))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("embedded credentials")
                .hasMessageNotContaining("password")
                .hasMessageNotContaining("user");
    }

    @Test
    void rejectsWeakJwtSecretsUnsafeCorsOriginsAndMixedProfiles() {
        MockEnvironment weakSecret = validProductionEnvironment();
        weakSecret.setProperty("JWT_SECRET", "short");
        assertThatThrownBy(() -> processor.validateProductionConfiguration(weakSecret))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");

        MockEnvironment wildcardCors = validProductionEnvironment();
        wildcardCors.setProperty("CORS_ALLOWED_ORIGINS", "https://shopsphere.example,*");
        assertThatThrownBy(() -> processor.validateProductionConfiguration(wildcardCors))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("without '*'");

        MockEnvironment insecureCors = validProductionEnvironment();
        insecureCors.setProperty("CORS_ALLOWED_ORIGINS", "http://shopsphere.example");
        assertThatThrownBy(() -> processor.validateProductionConfiguration(insecureCors))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must use HTTPS");

        MockEnvironment mixedProfiles = validProductionEnvironment();
        mixedProfiles.setActiveProfiles("prod", "dev");
        assertThatThrownBy(() -> processor.validateProductionConfiguration(mixedProfiles))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("cannot be combined");
    }

    @Test
    void ignoresValidationOutsideProductionProfiles() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("dev");

        processor.validateProductionConfiguration(environment);
    }

    private static MockEnvironment validProductionEnvironment() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        environment.setProperty("DB_URL", "jdbc:postgresql://db.example.com:5432/shopsphere?sslmode=require");
        environment.setProperty("DB_USERNAME", "shopsphere_test");
        environment.setProperty("DB_PASSWORD", "not-a-real-password");
        environment.setProperty("JWT_SECRET", "test-only-production-secret-with-at-least-32-bytes");
        environment.setProperty("CORS_ALLOWED_ORIGINS", "https://shopsphere.example");
        return environment;
    }
}
