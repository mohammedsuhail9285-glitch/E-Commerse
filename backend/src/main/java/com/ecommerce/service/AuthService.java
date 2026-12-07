package com.ecommerce.service;

import com.ecommerce.dto.AuthResponse;
import com.ecommerce.dto.ChangePasswordRequest;
import com.ecommerce.dto.LoginRequest;
import com.ecommerce.dto.RegisterRequest;
import com.ecommerce.dto.UserResponse;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.mapper.UserMapper;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.security.TokenRevocationService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles customer registration (always assigning CUSTOMER role), credential verification,
 * JWT session issuance, and logout token revocation.
 */
@Service
@Transactional(readOnly = true)
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final int MIN_ADMIN_PASSWORD_LENGTH = 12;
    private static final int MAX_BCRYPT_BYTES = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final TokenRevocationService tokenRevocationService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            TokenRevocationService tokenRevocationService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.tokenRevocationService = tokenRevocationService;
    }

    /**
     * Pairs a safe API response payload with the signed session JWT cookie value.
     */
    public record AuthResult(AuthResponse response, String token) {
    }

    @Transactional
    public AuthResult register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException("An account with this email address already exists.");
        }

        User user = new User();
        user.setFullName(request.fullName().trim());
        user.setEmail(normalizedEmail);
        user.setPhone(normalizeOptionalPhone(request.phone()));
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        // Self-registration is strictly locked to CUSTOMER to prevent privilege escalation
        user.setRole(Role.CUSTOMER);
        user.setActive(Boolean.TRUE);

        User saved;
        try {
            saved = userRepository.save(user);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("An account with this email address already exists.");
        }

        String token = jwtService.generateToken(saved);
        AuthResponse response = new AuthResponse(
                UserMapper.toResponse(saved),
                true,
                "Registration successful.",
                jwtService.getExpirationSeconds()
        );
        return new AuthResult(response, token);
    }

    public AuthResult login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(normalizedEmail, request.password())
            );
        } catch (AuthenticationException ex) {
            throw new BadCredentialsException("Invalid email or password.");
        }

        ShopSphereUserDetails principal = (ShopSphereUserDetails) authentication.getPrincipal();
        User user = principal.getUser();
        String token = jwtService.generateToken(user);

        AuthResponse response = new AuthResponse(
                UserMapper.toResponse(user),
                true,
                "Login successful.",
                jwtService.getExpirationSeconds()
        );
        return new AuthResult(response, token);
    }

    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        try {
            Claims claims = jwtService.parseAndValidate(rawToken);
            Date expiration = claims.getExpiration();
            if (claims.getId() != null && expiration != null) {
                tokenRevocationService.revoke(claims.getId(), expiration.toInstant());
            }
        } catch (JwtException | IllegalArgumentException ex) {
            // Logout remains idempotent even if the presented token already expired or is malformed
        }
    }

    public UserResponse getCurrentUser(String email) {
        String normalizedEmail = normalizeEmail(email);
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
        return UserMapper.toResponse(user);
    }

    /**
     * Rotates the authenticated administrator's password after validating current credentials,
     * password strength, and confirmation match, then invalidates all previously issued JWTs.
     */
    @Transactional
    public void changeAdminPassword(
            String authenticatedEmail,
            ChangePasswordRequest request,
            String currentRawToken
    ) {
        String normalizedEmail = normalizeEmail(authenticatedEmail);
        if (normalizedEmail.isEmpty()) {
            throw new InsufficientAuthenticationException("Authentication is required.");
        }

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));

        if (!Boolean.TRUE.equals(user.getActive()) || user.getRole() != Role.ADMIN) {
            throw new ForbiddenOperationException("Only an active administrator can change this password.");
        }

        String currentPassword = request.currentPassword();
        String newPassword = request.newPassword();
        String confirmPassword = request.confirmPassword();

        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect.");
        }

        validateAdminPasswordPolicy(newPassword);

        if (!newPassword.equals(confirmPassword)) {
            throw new BadRequestException("New password and confirmation password do not match.");
        }

        if (newPassword.equals(currentPassword) || passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new BadRequestException("New password must be different from your current password.");
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.incrementTokenVersion();
        userRepository.saveAndFlush(user);

        logout(currentRawToken);
        log.info("Administrator password rotated for account id={} (tokenVersion={}).",
                user.getId(), user.getTokenVersion());
    }

    private static void validateAdminPasswordPolicy(String newPassword) {
        if (newPassword == null || newPassword.length() < MIN_ADMIN_PASSWORD_LENGTH) {
            throw new BadRequestException("New password must be at least 12 characters long.");
        }
        if (newPassword.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_BYTES) {
            throw new BadRequestException("New password must not exceed 72 UTF-8 bytes.");
        }
        if (Character.isWhitespace(newPassword.charAt(0))
                || Character.isWhitespace(newPassword.charAt(newPassword.length() - 1))) {
            throw new BadRequestException("New password must not start or end with spaces.");
        }

        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        boolean hasSpecial = false;
        for (int i = 0; i < newPassword.length(); i++) {
            char ch = newPassword.charAt(i);
            if (Character.isUpperCase(ch)) {
                hasUpper = true;
            } else if (Character.isLowerCase(ch)) {
                hasLower = true;
            } else if (Character.isDigit(ch)) {
                hasDigit = true;
            } else if (!Character.isWhitespace(ch)) {
                hasSpecial = true;
            }
        }

        if (!hasUpper || !hasLower || !hasDigit || !hasSpecial) {
            throw new BadRequestException(
                    "New password must include uppercase, lowercase, number, and special characters."
            );
        }
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeOptionalPhone(String phone) {
        if (phone == null) {
            return null;
        }
        String trimmed = phone.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
