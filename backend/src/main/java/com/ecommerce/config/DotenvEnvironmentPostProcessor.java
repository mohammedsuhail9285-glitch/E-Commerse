package com.ecommerce.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.Profiles;
import org.springframework.core.env.StandardEnvironment;

/**
 * Loads variables from a local {@code .env} file (searching {@code .env} and {@code backend/.env})
 * before Spring Boot resolves {@code application.yml} placeholders. It is disabled for production
 * profiles; elsewhere, OS environment variables and JVM system properties retain higher precedence.
 */
public class DotenvEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String PROPERTY_SOURCE_NAME = "dotenv";
    private static final List<Path> DEFAULT_CANDIDATES = List.of(
            Path.of(".env"),
            Path.of("backend", ".env")
    );

    @Override
    public int getOrder() {
        return ConfigDataEnvironmentPostProcessor.ORDER - 1;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        loadFromCandidates(environment, DEFAULT_CANDIDATES);
    }

    static void loadFromCandidates(ConfigurableEnvironment environment, List<Path> candidates) {
        if (environment.acceptsProfiles(Profiles.of("prod", "production"))) {
            return;
        }
        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate) && Files.isReadable(candidate)) {
                Map<String, Object> parsed = parseEnvFile(candidate);
                if (!parsed.isEmpty()) {
                    MutablePropertySources sources = environment.getPropertySources();
                    MapPropertySource propertySource = new MapPropertySource(PROPERTY_SOURCE_NAME, parsed);
                    if (sources.contains(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME)) {
                        sources.addAfter(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, propertySource);
                    } else {
                        sources.addLast(propertySource);
                    }
                }
                return;
            }
        }
    }

    static Map<String, Object> parseEnvFile(Path envPath) {
        Map<String, Object> values = new LinkedHashMap<>();
        try {
            List<String> lines = Files.readAllLines(envPath, StandardCharsets.UTF_8);
            for (String rawLine : lines) {
                String trimmed = rawLine.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                if (trimmed.startsWith("export ")) {
                    trimmed = trimmed.substring("export ".length()).trim();
                }
                int eqIdx = trimmed.indexOf('=');
                if (eqIdx <= 0) {
                    continue;
                }
                String key = trimmed.substring(0, eqIdx).trim();
                String value = normalizeValue(trimmed.substring(eqIdx + 1).trim());
                if (!key.isEmpty() && !value.isEmpty()) {
                    values.put(key, value);
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read .env file at " + envPath.toAbsolutePath(), ex);
        }
        return values;
    }

    private static String normalizeValue(String rawValue) {
        if (rawValue.length() >= 2) {
            boolean doubleQuoted = rawValue.startsWith("\"") && rawValue.endsWith("\"");
            boolean singleQuoted = rawValue.startsWith("'") && rawValue.endsWith("'");
            if (doubleQuoted || singleQuoted) {
                return rawValue.substring(1, rawValue.length() - 1);
            }
        }
        int inlineCommentIdx = rawValue.indexOf(" #");
        if (inlineCommentIdx >= 0) {
            return rawValue.substring(0, inlineCommentIdx).trim();
        }
        return rawValue;
    }
}
