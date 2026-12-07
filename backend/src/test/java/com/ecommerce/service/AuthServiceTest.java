package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.dto.ChangePasswordRequest;
import com.ecommerce.dto.LoginRequest;
import com.ecommerce.dto.RegisterRequest;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.security.TokenRevocationService;
import com.ecommerce.service.AuthService.AuthResult;
import io.jsonwebtoken.Claims;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {

    private UserRepository userRepository;
    private PasswordEncoder passwordEncoder;
    private AuthenticationManager authenticationManager;
    private JwtService jwtService;
    private TokenRevocationService tokenRevocationService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        authenticationManager = mock(AuthenticationManager.class);
        jwtService = new JwtService("", 86400000L, "shopsphere_auth", false);
        tokenRevocationService = new TokenRevocationService();
        authService = new AuthService(
                userRepository, passwordEncoder, authenticationManager, jwtService, tokenRevocationService
        );
    }

    @Test
    void registerHashesPasswordWithBCryptAssignsCustomerRoleAndIssuesValidJwt() {
        when(userRepository.existsByEmailIgnoreCase("aarav@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId(42L);
            saved.setCreatedAt(Instant.now());
            return saved;
        });

        AuthResult result = authService.register(new RegisterRequest(
                " Aarav Sharma ",
                " AARAV@Example.com ",
                " +91 9876543210 ",
                "PlainSecretPass99"
        ));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User persisted = userCaptor.getValue();

        assertThat(persisted.getEmail()).isEqualTo("aarav@example.com");
        assertThat(persisted.getFullName()).isEqualTo("Aarav Sharma");
        assertThat(persisted.getRole()).isEqualTo(Role.CUSTOMER);
        assertThat(persisted.getPasswordHash()).isNotEqualTo("PlainSecretPass99");
        assertThat(passwordEncoder.matches("PlainSecretPass99", persisted.getPasswordHash())).isTrue();

        assertThat(result.response().user().role()).isEqualTo(Role.CUSTOMER);
        assertThat(result.response().user().email()).isEqualTo("aarav@example.com");

        Claims claims = jwtService.parseAndValidate(result.token());
        assertThat(claims.getSubject()).isEqualTo("aarav@example.com");
        assertThat(claims.get("role", String.class)).isEqualTo("CUSTOMER");
        assertThat(claims.get("uid", Long.class)).isEqualTo(42L);
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(userRepository.existsByEmailIgnoreCase("dup@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(new RegisterRequest(
                "Dup User", "dup@example.com", null, "StrongPass123"
        )))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("already exists");

        verify(userRepository, never()).save(any());
    }

    @Test
    void loginVerifiesCredentialsAndLogoutRevokesTokenJti() {
        User user = new User();
        user.setId(7L);
        user.setFullName("Riya Kapoor");
        user.setEmail("riya@example.com");
        user.setPasswordHash(passwordEncoder.encode("SecretPass99"));
        user.setRole(Role.ADMIN);
        user.setActive(true);
        ShopSphereUserDetails userDetails = new ShopSphereUserDetails(user);

        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities()));

        AuthResult loginResult = authService.login(new LoginRequest("riya@example.com", "SecretPass99"));
        assertThat(loginResult.response().user().role()).isEqualTo(Role.ADMIN);

        Claims claims = jwtService.parseAndValidate(loginResult.token());
        assertThat(tokenRevocationService.isRevoked(claims.getId())).isFalse();

        authService.logout(loginResult.token());
        assertThat(tokenRevocationService.isRevoked(claims.getId())).isTrue();

        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.login(new LoginRequest("riya@example.com", "wrong")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Invalid email or password");
    }

    @Test
    void changeAdminPasswordHashesNewPasswordRotatesTokenVersionAndRevokesSessionToken() {
        User admin = new User();
        admin.setId(1L);
        admin.setFullName("ShopSphere Administrator");
        admin.setEmail("admin@example.com");
        admin.setPasswordHash(passwordEncoder.encode("InitialAdmin#2026"));
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        admin.setTokenVersion(0L);

        String existingToken = jwtService.generateToken(admin);
        Claims oldClaims = jwtService.parseAndValidate(existingToken);

        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(admin));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        ChangePasswordRequest validRequest = new ChangePasswordRequest(
                "InitialAdmin#2026",
                "RotatedAdmin!2026",
                "RotatedAdmin!2026"
        );
        assertThat(validRequest.toString())
                .doesNotContain("InitialAdmin#2026")
                .doesNotContain("RotatedAdmin!2026");

        authService.changeAdminPassword("admin@example.com", validRequest, existingToken);

        verify(userRepository).saveAndFlush(admin);
        assertThat(passwordEncoder.matches("InitialAdmin#2026", admin.getPasswordHash())).isFalse();
        assertThat(passwordEncoder.matches("RotatedAdmin!2026", admin.getPasswordHash())).isTrue();
        assertThat(admin.getTokenVersion()).isEqualTo(1L);
        assertThat(tokenRevocationService.isRevoked(oldClaims.getId())).isTrue();

        String refreshedToken = jwtService.generateToken(admin);
        Claims newClaims = jwtService.parseAndValidate(refreshedToken);
        assertThat(jwtService.extractTokenVersion(newClaims)).isEqualTo(1L);
    }

    @Test
    void changeAdminPasswordRejectsWrongCurrentWeakMismatchSamePasswordAndCustomers() {
        User admin = new User();
        admin.setId(1L);
        admin.setFullName("ShopSphere Administrator");
        admin.setEmail("admin@example.com");
        admin.setPasswordHash(passwordEncoder.encode("CurrentAdmin#2026"));
        admin.setRole(Role.ADMIN);
        admin.setActive(true);

        User customer = new User();
        customer.setId(2L);
        customer.setFullName("Customer Buyer");
        customer.setEmail("buyer@example.com");
        customer.setPasswordHash(passwordEncoder.encode("CurrentBuyer#2026"));
        customer.setRole(Role.CUSTOMER);
        customer.setActive(true);

        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(admin));
        when(userRepository.findByEmailIgnoreCase("buyer@example.com")).thenReturn(Optional.of(customer));

        assertThatThrownBy(() -> authService.changeAdminPassword(
                "admin@example.com",
                new ChangePasswordRequest("WrongCurrent#2026", "RotatedAdmin!2026", "RotatedAdmin!2026"),
                null
        ))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Current password is incorrect");

        assertThatThrownBy(() -> authService.changeAdminPassword(
                "admin@example.com",
                new ChangePasswordRequest("CurrentAdmin#2026", "RotatedAdmin!2026", "DifferentAdmin!2026"),
                null
        ))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("do not match");

        assertThatThrownBy(() -> authService.changeAdminPassword(
                "admin@example.com",
                new ChangePasswordRequest("CurrentAdmin#2026", "Weak123!", "Weak123!"),
                null
        ))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("at least 12 characters");

        assertThatThrownBy(() -> authService.changeAdminPassword(
                "admin@example.com",
                new ChangePasswordRequest("CurrentAdmin#2026", "nouppercase123!", "nouppercase123!"),
                null
        ))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("uppercase, lowercase, number, and special");

        assertThatThrownBy(() -> authService.changeAdminPassword(
                "admin@example.com",
                new ChangePasswordRequest("CurrentAdmin#2026", " LedSpacePass#2026", " LedSpacePass#2026"),
                null
        ))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("start or end with spaces");

        assertThatThrownBy(() -> authService.changeAdminPassword(
                "admin@example.com",
                new ChangePasswordRequest("CurrentAdmin#2026", "CurrentAdmin#2026", "CurrentAdmin#2026"),
                null
        ))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("different from your current password");

        assertThatThrownBy(() -> authService.changeAdminPassword(
                "buyer@example.com",
                new ChangePasswordRequest("CurrentBuyer#2026", "RotatedBuyer!2026", "RotatedBuyer!2026"),
                null
        ))
                .isInstanceOf(ForbiddenOperationException.class);

        assertThat(admin.getTokenVersion()).isEqualTo(0L);
        verify(userRepository, never()).saveAndFlush(any());
    }
}
