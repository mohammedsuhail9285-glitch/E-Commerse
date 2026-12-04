package com.ecommerce.security;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Tracks revoked JWT token IDs (JTIs) until their natural expiration time so logout
 * immediately invalidates both cookies and captured Bearer tokens.
 */
@Service
public class TokenRevocationService {

    private final Map<String, Instant> revokedTokens = new ConcurrentHashMap<>();

    public void revoke(String jti, Instant expiresAt) {
        if (jti == null || jti.isBlank() || expiresAt == null) {
            return;
        }
        pruneExpired(Instant.now());
        revokedTokens.put(jti, expiresAt);
    }

    public boolean isRevoked(String jti) {
        if (jti == null || jti.isBlank()) {
            return false;
        }
        Instant expiry = revokedTokens.get(jti);
        if (expiry == null) {
            return false;
        }
        if (expiry.isBefore(Instant.now())) {
            revokedTokens.remove(jti);
            return false;
        }
        return true;
    }

    private void pruneExpired(Instant now) {
        if (revokedTokens.size() > 512) {
            revokedTokens.entrySet().removeIf(entry -> entry.getValue().isBefore(now));
        }
    }
}
