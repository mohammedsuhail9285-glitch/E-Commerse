package com.ecommerce.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

class DotenvEnvironmentPostProcessorTest {

    @TempDir
    Path tempDir;

    @Test
    void parsesPostgreSqlEnvVariablesWithQuotesAndSpecialCharacters() throws Exception {
        Path envFile = tempDir.resolve(".env");
        Files.writeString(envFile, """
                # PostgreSQL configuration
                SERVER_PORT=8080
                DB_URL=jdbc:postgresql://localhost:5432/ecommerce_db
                DB_USERNAME=postgres
                DB_PASSWORD="p@ss#word&123"
                """);

        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME
        );
        DotenvEnvironmentPostProcessor.loadFromCandidates(environment, List.of(envFile));

        assertThat(environment.getProperty("SERVER_PORT")).isEqualTo("8080");
        assertThat(environment.getProperty("DB_URL")).isEqualTo("jdbc:postgresql://localhost:5432/ecommerce_db");
        assertThat(environment.getProperty("DB_USERNAME")).isEqualTo("postgres");
        assertThat(environment.getProperty("DB_PASSWORD")).isEqualTo("p@ss#word&123");
    }

    @Test
    void osEnvironmentVariablesOverrideDotenvValues() throws Exception {
        Path envFile = tempDir.resolve(".env");
        Files.writeString(envFile, "DB_USERNAME=dotenv_user\n");

        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME
        );
        environment.getPropertySources().addFirst(
                new MapPropertySource(
                        StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                        Map.of("DB_USERNAME", "postgres")
                )
        );

        DotenvEnvironmentPostProcessor.loadFromCandidates(environment, List.of(envFile));

        assertThat(environment.getProperty("DB_USERNAME")).isEqualTo("postgres");
    }

    @Test
    void productionProfilesNeverLoadDotenvValues() throws Exception {
        Path envFile = tempDir.resolve(".env");
        Files.writeString(envFile, "DB_URL=jdbc:postgresql://localhost:5432/ecommerce_db\n");

        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME
        );
        environment.setActiveProfiles("prod");

        DotenvEnvironmentPostProcessor.loadFromCandidates(environment, List.of(envFile));

        assertThat(environment.getProperty("DB_URL")).isNull();
    }
}
