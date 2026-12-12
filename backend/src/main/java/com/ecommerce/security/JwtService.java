package com.ecommerce.security;

import com.ecommerce.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

/**
 * Signs and validates HS256 JWT tokens and builds HttpOnly session cookies.
 */
@Service
public class JwtService {

    public static final String TOKEN_VERSION_CLAIM = "tv";

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);

    private final SecretKey secretKey;
    private final long expirationMs;
    private final String cookieName;
    private final boolean cookieSecure;
    private final String cookieSameSite;

    public JwtService(
            String configuredSecret,
            long expirationMs,
            String cookieName,
            boolean cookieSecure
    ) {
        this(configuredSecret, expirationMs, cookieName, cookieSecure, "Lax", false, null);
    }

    public JwtService(
            String configuredSecret,
            long expirationMs,
            String cookieName,
            boolean cookieSecure,
            String cookieSameSite,
            boolean requirePersistentSecret
    ) {
        this(configuredSecret, expirationMs, cookieName, cookieSecure, cookieSameSite, requirePersistentSecret, null);
    }

    @Autowired
    public JwtService(
            @Value("${app.security.jwt.secret:}") String configuredSecret,
            @Value("${app.security.jwt.expiration-ms:86400000}") long expirationMs,
            @Value("${app.security.jwt.cookie-name:shopsphere_auth}") String cookieName,
            @Value("${app.security.jwt.cookie-secure:false}") boolean cookieSecure,
            @Value("${app.security.jwt.cookie-same-site:Lax}") String cookieSameSite,
            @Value("${app.security.jwt.require-persistent-secret:false}") boolean requirePersistentSecret,
            Environment environment
    ) {
        if (expirationMs <= 0) {
            throw new IllegalArgumentException("JWT expirationMs must be positive.");
        }
        if (cookieName == null || cookieName.isBlank()) {
            throw new IllegalArgumentException("JWT cookie name must not be blank.");
        }
        String normalizedSameSite = normalizeSameSite(cookieSameSite);
        if ("None".equals(normalizedSameSite) && !cookieSecure) {
            throw new IllegalStateException("JWT_COOKIE_SAME_SITE=None requires JWT_COOKIE_SECURE=true.");
        }
        boolean productionProfile = isProductionProfile(environment);
        if (productionProfile && !cookieSecure) {
            throw new IllegalStateException("JWT_COOKIE_SECURE must be true in production.");
        }
        if (productionProfile && !"None".equals(normalizedSameSite)) {
            throw new IllegalStateException("JWT_COOKIE_SAME_SITE must be None in production.");
        }
        boolean productionMode = requirePersistentSecret || cookieSecure || isProductionProfile(environment);
        this.secretKey = resolveSigningKey(configuredSecret, productionMode);
        this.expirationMs = expirationMs;
        this.cookieName = cookieName.trim();
        this.cookieSecure = cookieSecure;
        this.cookieSameSite = normalizedSameSite;
    }

    public String generateToken(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusMillis(expirationMs);
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(user.getEmail())
                .claim("uid", user.getId())
                .claim("role", user.getRole().name())
                .claim(TOKEN_VERSION_CLAIM, user.getTokenVersion())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(secretKey)
                .compact();
    }

    public Claims parseAndValidate(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public Long extractTokenVersion(Claims claims) {
        if (claims == null) {
            return null;
        }
        Object rawVersion = claims.get(TOKEN_VERSION_CLAIM);
        if (rawVersion instanceof Number number) {
            return number.longValue();
        }
        return null;
    }

    public ResponseCookie buildAuthCookie(String token) {
        return ResponseCookie.from(cookieName, token)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite(cookieSameSite)
                .path("/")
                .maxAge(Duration.ofMillis(expirationMs))
                .build();
    }

    public ResponseCookie buildLogoutCookie() {
        return ResponseCookie.from(cookieName, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite(cookieSameSite)
                .path("/")
                .maxAge(Duration.ZERO)
                .build();
    }

    public String getCookieName() {
        return cookieName;
    }

    public String getCookieSameSite() {
        return cookieSameSite;
    }

    public boolean isCookieSecure() {
        return cookieSecure;
    }

    public long getExpirationSeconds() {
        return Math.max(1L, expirationMs / 1000L);
    }

    private static boolean isProductionProfile(Environment environment) {
        return environment != null && environment.acceptsProfiles(Profiles.of("prod", "production"));
    }

    private static String normalizeSameSite(String rawSameSite) {
        if (rawSameSite == null || rawSameSite.isBlank()) {
            throw new IllegalArgumentException("JWT_COOKIE_SAME_SITE must be one of: Lax, Strict, None.");
        }
        return switch (rawSameSite.trim().toLowerCase(Locale.ROOT)) {
            case "lax" -> "Lax";
            case "strict" -> "Strict";
            case "none" -> "None";
            default -> throw new IllegalArgumentException(
                    "JWT_COOKIE_SAME_SITE must be one of: Lax, Strict, None."
            );
        };
    }

    private static SecretKey resolveSigningKey(String configuredSecret, boolean productionMode) {
        if (configuredSecret == null || configuredSecret.isBlank()) {
            if (productionMode) {
                throw new IllegalStateException(
                        "JWT_SECRET must be configured with at least 32 bytes (256 bits) in production."
                );
            }
            log.warn("No JWT_SECRET configured; generated an ephemeral HS256 signing key for local development. Configure JWT_SECRET for persistent sessions.");
            return Jwts.SIG.HS256.key().build();
        }

        String trimmed = configuredSecret.trim();
        byte[] keyBytes;
        try {
            byte[] decoded = Decoders.BASE64.decode(trimmed);
            keyBytes = decoded.length >= 32 ? decoded : trimmed.getBytes(StandardCharsets.UTF_8);
        } catch (DecodingException | IllegalArgumentException ex) {
            keyBytes = trimmed.getBytes(StandardCharsets.UTF_8);
        }

        if (keyBytes.length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET must be at least 32 bytes (256 bits) for HS256 signing."
            );
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }
}
