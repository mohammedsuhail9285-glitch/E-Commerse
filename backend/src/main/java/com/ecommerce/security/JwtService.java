package com.ecommerce.security;

import com.ecommerce.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

/**
 * Signs and validates HS256 JWT tokens and builds HttpOnly session cookies.
 */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);

    private final SecretKey secretKey;
    private final long expirationMs;
    private final String cookieName;
    private final boolean cookieSecure;

    public JwtService(
            @Value("${app.security.jwt.secret:}") String configuredSecret,
            @Value("${app.security.jwt.expiration-ms:86400000}") long expirationMs,
            @Value("${app.security.jwt.cookie-name:shopsphere_auth}") String cookieName,
            @Value("${app.security.jwt.cookie-secure:false}") boolean cookieSecure
    ) {
        if (expirationMs <= 0) {
            throw new IllegalArgumentException("JWT expirationMs must be positive.");
        }
        this.secretKey = resolveSigningKey(configuredSecret);
        this.expirationMs = expirationMs;
        this.cookieName = cookieName;
        this.cookieSecure = cookieSecure;
    }

    public String generateToken(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusMillis(expirationMs);
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(user.getEmail())
                .claim("uid", user.getId())
                .claim("role", user.getRole().name())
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

    public ResponseCookie buildAuthCookie(String token) {
        return ResponseCookie.from(cookieName, token)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ofMillis(expirationMs))
                .build();
    }

    public ResponseCookie buildLogoutCookie() {
        return ResponseCookie.from(cookieName, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ZERO)
                .build();
    }

    public String getCookieName() {
        return cookieName;
    }

    public long getExpirationSeconds() {
        return Math.max(1L, expirationMs / 1000L);
    }

    private static SecretKey resolveSigningKey(String configuredSecret) {
        if (configuredSecret == null || configuredSecret.isBlank()) {
            log.warn("No JWT_SECRET configured; generated an ephemeral HS256 signing key for this run. Configure JWT_SECRET in backend/.env for persistent sessions.");
            return Jwts.SIG.HS256.key().build();
        }

        String trimmed = configuredSecret.trim();
        byte[] keyBytes;
        try {
            byte[] decoded = Decoders.BASE64.decode(trimmed);
            keyBytes = decoded.length >= 32 ? decoded : trimmed.getBytes(StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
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
