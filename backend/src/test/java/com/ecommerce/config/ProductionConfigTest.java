package com.ecommerce.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.SellerRepository;
import org.mockito.ArgumentMatchers;

import org.springframework.jdbc.core.ResultSetExtractor;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;

class ProductionConfigTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer());

    @Test
    void serverPortFollowsPortThenServerPortThen8080Priority() {
        contextRunner.run(context ->
                assertThat(context.getEnvironment().getProperty("server.port")).isEqualTo("8080")
        );

        contextRunner
                .withPropertyValues("SERVER_PORT=9090")
                .run(context ->
                        assertThat(context.getEnvironment().getProperty("server.port")).isEqualTo("9090")
                );

        contextRunner
                .withPropertyValues("PORT=10000", "SERVER_PORT=9090")
                .run(context ->
                        assertThat(context.getEnvironment().getProperty("server.port")).isEqualTo("10000")
                );
    }

    @Test
    void prodProfileAppliesCrossSiteHttpsCookieAndPersistentJwtDefaults() {
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "DB_URL=jdbc:postgresql://db.example.com/shopsphere",
                        "DB_USERNAME=shopsphere_test",
                        "DB_PASSWORD=not-a-real-password",
                        "JWT_SECRET=test-only-production-secret-with-at-least-32-bytes",
                        "CORS_ALLOWED_ORIGINS=https://shopsphere.example"
                )
                .run(context -> {
                    assertThat(context.getEnvironment().getProperty("app.seed.enabled")).isEqualTo("false");
                    assertThat(context.getEnvironment().getProperty("spring.datasource.url"))
                            .isEqualTo("jdbc:postgresql://db.example.com/shopsphere");
                    assertThat(context.getEnvironment().getProperty("spring.datasource.username"))
                            .isEqualTo("shopsphere_test");
                    assertThat(context.getEnvironment().getProperty("app.cors.allowed-origins"))
                            .isEqualTo("https://shopsphere.example");
                    assertThat(context.getEnvironment().getProperty("app.security.jwt.secret"))
                            .isEqualTo("test-only-production-secret-with-at-least-32-bytes");
                    assertThat(context.getEnvironment().getProperty("app.security.jwt.cookie-secure")).isEqualTo("true");
                    assertThat(context.getEnvironment().getProperty("app.security.jwt.cookie-same-site")).isEqualTo("None");
                    assertThat(context.getEnvironment().getProperty("app.security.jwt.require-persistent-secret"))
                            .isEqualTo("true");
                    assertThat(context.getEnvironment().getProperty("server.forward-headers-strategy"))
                            .isEqualTo("native");
                    assertThat(context.getEnvironment().getProperty("server.tomcat.remoteip.remote-ip-header"))
                            .isEqualTo("X-Forwarded-For");
                    assertThat(context.getEnvironment().getProperty("server.tomcat.remoteip.protocol-header"))
                            .isEqualTo("X-Forwarded-Proto");
                    assertThat(context.getEnvironment().getProperty("server.tomcat.remoteip.internal-proxies"))
                            .contains("10\\.\\d{1,3}");
                    assertThat(context.getEnvironment().getProperty(
                            "spring.datasource.hikari.initialization-fail-timeout"
                    )).isEqualTo("10000");
                });
    }

    @Test
    void sampleSeederRequiresExplicitOptInAndDevelopmentProfile() {
        contextRunner
                .withBean(ProductRepository.class, () -> mock(ProductRepository.class))
                .withBean(SellerRepository.class, () -> mock(SellerRepository.class))
                .withUserConfiguration(ProductSeeder.class)
                .run(context -> {
                    assertThat(context.getEnvironment().getProperty("app.seed.enabled")).isEqualTo("false");
                    assertThat(context).doesNotHaveBean(ProductSeeder.class);
                });

        contextRunner
                .withPropertyValues("spring.profiles.active=dev", "app.seed.enabled=true")
                .withBean(ProductRepository.class, () -> mock(ProductRepository.class))
                .withBean(SellerRepository.class, () -> mock(SellerRepository.class))
                .withUserConfiguration(ProductSeeder.class)
                .run(context -> assertThat(context).hasSingleBean(ProductSeeder.class));
    }

    @Test
    void productionProfileCannotRegisterSampleSeederEvenWithDevProfileAndExplicitOptIn() {
        contextRunner
                .withPropertyValues("spring.profiles.active=prod,dev", "app.seed.enabled=true")
                .withBean(ProductRepository.class, () -> mock(ProductRepository.class))
                .withBean(SellerRepository.class, () -> mock(SellerRepository.class))
                .withUserConfiguration(ProductSeeder.class)
                .run(context -> {
                    assertThat(context.getEnvironment().getProperty("app.seed.enabled")).isEqualTo("true");
                    assertThat(context).doesNotHaveBean(ProductSeeder.class);
                });
    }

    @Test
    void defaultProfileDoesNotTrustForwardedHeadersByDefault() {
        contextRunner.run(context -> {
            assertThat(context.getEnvironment().getProperty("server.forward-headers-strategy")).isEqualTo("none");
            assertThat(context.getEnvironment().getProperty("app.security.rate-limit.enabled")).isEqualTo("true");
        });
    }

    @Test
    void orderSequenceInitializerCanBeDisabledViaAppOrdersSequenceInit() {
        contextRunner
                .withBean(JdbcTemplate.class, () -> mock(JdbcTemplate.class))
                .withUserConfiguration(OrderSequenceInitializer.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(OrderSequenceInitializer.class);
                    JdbcTemplate template = context.getBean(JdbcTemplate.class);
                    context.getBean(OrderSequenceInitializer.class).run();
                    verify(template).execute("ALTER TABLE users ADD COLUMN IF NOT EXISTS token_version BIGINT NOT NULL DEFAULT 0");
                });

        JdbcTemplate upToDateTemplate = mock(JdbcTemplate.class);
        when(upToDateTemplate.query(anyString(), ArgumentMatchers.<ResultSetExtractor<Boolean>>any()))
                .thenReturn(Boolean.TRUE);
        contextRunner
                .withBean(JdbcTemplate.class, () -> upToDateTemplate)
                .withUserConfiguration(OrderSequenceInitializer.class)
                .run(context -> {
                    context.getBean(OrderSequenceInitializer.class).run();
                    verify(upToDateTemplate, never()).execute(anyString());
                });

        contextRunner
                .withBean(JdbcTemplate.class, () -> mock(JdbcTemplate.class))
                .withPropertyValues("APP_ORDERS_SEQUENCE_INIT=false")
                .withUserConfiguration(OrderSequenceInitializer.class)
                .run(context ->
                        assertThat(context).doesNotHaveBean(OrderSequenceInitializer.class)
                );
    }

    @Test
    void renderBlueprintDeclaresRazorpayAndCoreVariablesWithoutHardcodedSecrets() throws Exception {
        Path renderYaml = Files.exists(Path.of("render.yaml"))
                ? Path.of("render.yaml")
                : Path.of("..", "render.yaml");
        assertThat(renderYaml).exists();

        String content = Files.readString(renderYaml);

        for (String requiredKey : new String[]{
                "DB_URL",
                "DB_USERNAME",
                "DB_PASSWORD",
                "JWT_SECRET",
                "ADMIN_BOOTSTRAP_EMAIL",
                "ADMIN_BOOTSTRAP_PASSWORD",
                "CORS_ALLOWED_ORIGINS",
                "RAZORPAY_KEY_ID",
                "RAZORPAY_KEY_SECRET",
                "RAZORPAY_WEBHOOK_SECRET",
                "CLOUDINARY_CLOUD_NAME",
                "CLOUDINARY_API_KEY",
                "CLOUDINARY_API_SECRET"
        }) {
            assertThat(content).containsPattern("(?m)^\\s*-\\s*key:\\s*" + requiredKey + "\\s*$\\R\\s*sync:\\s*false\\s*$");
        }

        assertThat(content).doesNotContain("rzp_live_", "rzp_test_");
    }

    @Test
    void flywayBaselinesExistingSchemaSafelyAndSupportsEnvOverride() {
        contextRunner.run(context -> {
            assertThat(context.getEnvironment().getProperty("spring.flyway.enabled")).isEqualTo("true");
            assertThat(context.getEnvironment().getProperty("spring.flyway.locations"))
                    .isEqualTo("classpath:db/migration");
            assertThat(context.getEnvironment().getProperty("spring.flyway.baseline-on-migrate")).isEqualTo("true");
            assertThat(context.getEnvironment().getProperty("spring.flyway.baseline-version")).isEqualTo("1");
            assertThat(context.getEnvironment().getProperty("spring.flyway.validate-on-migrate")).isEqualTo("true");
        });

        contextRunner
                .withPropertyValues("FLYWAY_ENABLED=false", "FLYWAY_BASELINE_ON_MIGRATE=false")
                .run(context -> {
                    assertThat(context.getEnvironment().getProperty("spring.flyway.enabled")).isEqualTo("false");
                    assertThat(context.getEnvironment().getProperty("spring.flyway.baseline-on-migrate"))
                            .isEqualTo("false");
                });
    }

    @Test
    void stagingProfileUsesValidateAndSafeNoSeedDefaultsWithoutTouchingProd() {
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=staging",
                        "DB_URL=jdbc:postgresql://prod-example/neondb",
                        "STAGING_DB_URL=jdbc:postgresql://staging-example/neondb",
                        "STAGING_DB_USERNAME=staging_user",
                        "STAGING_DB_PASSWORD=staging_pass"
                )
                .run(context -> {
                    assertThat(context.getEnvironment().getProperty("spring.datasource.url"))
                            .isEqualTo("jdbc:postgresql://staging-example/neondb");
                    assertThat(context.getEnvironment().getProperty("spring.datasource.username"))
                            .isEqualTo("staging_user");
                    assertThat(context.getEnvironment().getProperty("spring.jpa.hibernate.ddl-auto"))
                            .isEqualTo("validate");
                    assertThat(context.getEnvironment().getProperty("spring.flyway.enabled")).isEqualTo("true");
                    assertThat(context.getEnvironment().getProperty("spring.flyway.baseline-on-migrate"))
                            .isEqualTo("true");
                    assertThat(context.getEnvironment().getProperty("spring.flyway.baseline-version"))
                            .isEqualTo("1");
                    assertThat(context.getEnvironment().getProperty("spring.datasource.hikari.connection-timeout"))
                            .isEqualTo("20000");
                    assertThat(context.getEnvironment().getProperty("app.seed.enabled")).isEqualTo("false");
                    assertThat(context.getEnvironment().getProperty("app.security.admin-init")).isEqualTo("false");
                    assertThat(context.getEnvironment().getProperty("app.payments.expiration-job-enabled"))
                            .isEqualTo("false");
                });
    }
}
