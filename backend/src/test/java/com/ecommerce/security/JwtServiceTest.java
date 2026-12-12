package com.ecommerce.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.env.MockEnvironment;

class JwtServiceTest {

    private static final String VALID_SECRET = "0123456789abcdef0123456789abcdef0123456789abcdef";

    @Test
    void localDefaultsAllowEphemeralSecretAndUseLaxNonSecureCookies() {
        MockEnvironment env = new MockEnvironment();
        JwtService jwtService = new JwtService("", 86400000L, "shopsphere_auth", false, "Lax", false, env);

        User user = sampleUser();
        String token = jwtService.generateToken(user);
        Claims claims = jwtService.parseAndValidate(token);

        assertThat(claims.getSubject()).isEqualTo("customer@example.com");
        assertThat(jwtService.extractTokenVersion(claims)).isEqualTo(0L);
        assertThat(jwtService.getCookieSameSite()).isEqualTo("Lax");
        assertThat(jwtService.isCookieSecure()).isFalse();

        ResponseCookie authCookie = jwtService.buildAuthCookie(token);
        assertThat(authCookie.isHttpOnly()).isTrue();
        assertThat(authCookie.isSecure()).isFalse();
        assertThat(authCookie.getSameSite()).isEqualTo("Lax");
        assertThat(authCookie.getPath()).isEqualTo("/");
        assertThat(authCookie.getMaxAge().getSeconds()).isEqualTo(86400L);

        ResponseCookie logoutCookie = jwtService.buildLogoutCookie();
        assertThat(logoutCookie.isHttpOnly()).isTrue();
        assertThat(logoutCookie.isSecure()).isFalse();
        assertThat(logoutCookie.getSameSite()).isEqualTo("Lax");
        assertThat(logoutCookie.getMaxAge().isZero()).isTrue();
    }

    @Test
    void productionHttpsConfigurationSupportsSameSiteNoneWithSecureCookie() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        JwtService jwtService = new JwtService(VALID_SECRET, 3600000L, "shopsphere_auth", true, "none", true, env);

        String token = jwtService.generateToken(sampleUser());
        ResponseCookie authCookie = jwtService.buildAuthCookie(token);
        ResponseCookie logoutCookie = jwtService.buildLogoutCookie();

        assertThat(authCookie.isHttpOnly()).isTrue();
        assertThat(authCookie.isSecure()).isTrue();
        assertThat(authCookie.getSameSite()).isEqualTo("None");
        assertThat(logoutCookie.isSecure()).isTrue();
        assertThat(logoutCookie.getSameSite()).isEqualTo("None");
        assertThat(logoutCookie.getMaxAge().isZero()).isTrue();
    }

    @Test
    void productionRequiresSecureCrossSiteCookiesEvenWhenOverridesAreProvided() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod", "dev");

        assertThatThrownBy(() ->
                new JwtService(VALID_SECRET, 3600000L, "shopsphere_auth", false, "Lax", false, env)
        )
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_COOKIE_SECURE must be true");

        assertThatThrownBy(() ->
                new JwtService(VALID_SECRET, 3600000L, "shopsphere_auth", true, "Lax", false, env)
        )
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_COOKIE_SAME_SITE must be None");
    }

    @Test
    void sameSiteNoneWithoutSecureFlagThrowsIllegalState() {
        MockEnvironment env = new MockEnvironment();
        assertThatThrownBy(() ->
                new JwtService(VALID_SECRET, 86400000L, "shopsphere_auth", false, "None", false, env)
        )
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_COOKIE_SECURE=true");
    }

    @Test
    void invalidSameSiteValueThrowsIllegalArgument() {
        MockEnvironment env = new MockEnvironment();
        assertThatThrownBy(() ->
                new JwtService(VALID_SECRET, 86400000L, "shopsphere_auth", false, "InvalidMode", false, env)
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Lax, Strict, None");
    }

    @Test
    void productionModesRejectMissingOrWeakJwtSecretWithoutExposingSecret() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");

        assertThatThrownBy(() ->
                new JwtService("", 86400000L, "shopsphere_auth", true, "None", false, prodEnv)
        )
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("256 bits");

        MockEnvironment defaultEnv = new MockEnvironment();
        assertThatThrownBy(() ->
                new JwtService("   ", 86400000L, "shopsphere_auth", true, "None", false, defaultEnv)
        )
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("256 bits");

        assertThatThrownBy(() ->
                new JwtService("", 86400000L, "shopsphere_auth", false, "Lax", true, defaultEnv)
        )
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("256 bits");

        String weakSecret = "too-short-secret-value";
        assertThatThrownBy(() ->
                new JwtService(weakSecret, 86400000L, "shopsphere_auth", true, "None", true, prodEnv)
        )
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("256 bits")
                .hasMessageNotContaining(weakSecret);

        String strongUtf8SecretWithDashes = "shopsphere-production-secret-key-at-least-32-bytes";
        JwtService nonBase64ProdService = new JwtService(
                strongUtf8SecretWithDashes, 86400000L, "shopsphere_auth", true, "None", true, prodEnv
        );
        String token = nonBase64ProdService.generateToken(sampleUser());
        assertThat(nonBase64ProdService.parseAndValidate(token).getSubject()).isEqualTo("customer@example.com");
    }

    private static User sampleUser() {
        User user = new User();
        user.setId(1L);
        user.setEmail("customer@example.com");
        user.setFullName("Test Customer");
        user.setRole(Role.CUSTOMER);
        user.setActive(true);
        return user;
    }
}
