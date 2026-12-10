package com.ecommerce.service;

import com.ecommerce.dto.SellerAuthResponse;
import com.ecommerce.dto.SellerProfileResponse;
import com.ecommerce.dto.SellerProfileUpdateRequest;
import com.ecommerce.dto.SellerRegisterRequest;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.entity.SellerKycDocument;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.mapper.SellerMapper;
import com.ecommerce.mapper.UserMapper;
import com.ecommerce.repository.SellerKycDocumentRepository;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.security.JwtService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles seller onboarding registration (always pending admin verification),
 * self-service business profile updates, and strict operational access guards.
 */
@Service
@Transactional(readOnly = true)
public class SellerAccountService {

    private static final Logger log = LoggerFactory.getLogger(SellerAccountService.class);
    private static final int MAX_BCRYPT_BYTES = 72;
    private static final int MAX_SLUG_LENGTH = 150;

    private final UserRepository userRepository;
    private final SellerRepository sellerRepository;
    private final SellerKycDocumentRepository kycDocumentRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public SellerAccountService(
            UserRepository userRepository,
            SellerRepository sellerRepository,
            SellerKycDocumentRepository kycDocumentRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.sellerRepository = sellerRepository;
        this.kycDocumentRepository = kycDocumentRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public record SellerAuthResult(SellerAuthResponse response, String token) {
    }

    @Transactional
    public SellerAuthResult registerSeller(SellerRegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException("An account with this email address already exists.");
        }
        validatePassword(request.password());

        String normalizedServiceCities = SellerMapper.normalizeServiceCities(request.serviceCities());
        if (normalizedServiceCities == null || normalizedServiceCities.isEmpty()) {
            throw new BadRequestException("Please enter at least one serviceable city.");
        }

        User user = new User();
        user.setFullName(request.ownerName().trim());
        user.setEmail(normalizedEmail);
        user.setPhone(request.phone().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(Role.SELLER);
        user.setActive(Boolean.TRUE);

        User savedUser;
        try {
            savedUser = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("An account with this email address already exists.");
        }

        Seller seller = new Seller();
        seller.setUser(savedUser);
        seller.setOwnerName(request.ownerName().trim());
        seller.setShopName(request.shopName().trim());
        seller.setSlug(generateUniqueSlug(request.shopName()));
        seller.setBusinessName(request.businessName().trim());
        seller.setBusinessType(request.businessType());
        seller.setDescription(trimToNull(request.description()));
        seller.setSupportEmail(
                trimToNull(request.supportEmail()) != null
                        ? normalizeEmail(request.supportEmail())
                        : normalizedEmail
        );
        seller.setSupportPhone(
                trimToNull(request.supportPhone()) != null
                        ? request.supportPhone().trim()
                        : request.phone().trim()
        );
        seller.setAddressLine1(request.addressLine1().trim());
        seller.setAddressLine2(trimToNull(request.addressLine2()));
        seller.setCity(request.city().trim());
        seller.setState(request.state().trim());
        seller.setPostalCode(request.postalCode().trim().toUpperCase(Locale.ROOT));
        seller.setServiceCities(normalizedServiceCities);
        seller.setPanMasked(SellerMapper.maskPan(request.panNumber()));
        seller.setGstin(SellerMapper.normalizeOptionalGstin(request.gstin()));
        // Sellers can never approve or activate themselves or set custom commission on registration
        seller.setApprovalStatus(SellerApprovalStatus.PENDING_APPROVAL);
        seller.setActive(Boolean.FALSE);
        seller.setHouseSeller(Boolean.FALSE);
        seller.setCommissionRate(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));

        Seller savedSeller;
        try {
            savedSeller = sellerRepository.saveAndFlush(seller);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("Unable to reserve a unique shop identifier. Please retry.");
        }

        String token = jwtService.generateToken(savedUser);
        SellerProfileResponse profile = SellerMapper.toProfileResponse(savedSeller, List.of());
        SellerAuthResponse response = new SellerAuthResponse(
                UserMapper.toResponse(savedUser),
                profile,
                true,
                "Seller account registered cleanly. Upload your KYC documents to complete admin verification.",
                jwtService.getExpirationSeconds()
        );
        log.info("Registered pending seller id={} (slug={}) awaiting admin verification.",
                savedSeller.getId(), savedSeller.getSlug());
        return new SellerAuthResult(response, token);
    }

    public SellerProfileResponse getAuthenticatedSellerProfile(Long userId) {
        Seller seller = loadOwnedSeller(userId);
        List<SellerKycDocument> docs = kycDocumentRepository.findBySellerIdOrderByDocumentTypeAsc(seller.getId());
        return SellerMapper.toProfileResponse(seller, docs);
    }

    @Transactional
    public SellerProfileResponse updateAuthenticatedSellerProfile(
            Long userId,
            SellerProfileUpdateRequest request
    ) {
        Seller seller = loadOwnedSeller(userId);
        if (seller.getApprovalStatus() == SellerApprovalStatus.SUSPENDED) {
            throw new ForbiddenOperationException("Suspended seller accounts cannot modify shop profile details.");
        }

        String normalizedServiceCities = SellerMapper.normalizeServiceCities(request.serviceCities());
        if (normalizedServiceCities == null || normalizedServiceCities.isEmpty()) {
            throw new BadRequestException("Please enter at least one serviceable city.");
        }

        boolean wasApproved = seller.getApprovalStatus() == SellerApprovalStatus.APPROVED;
        String newBusinessName = request.businessName().trim();
        String newGstin = SellerMapper.normalizeOptionalGstin(request.gstin());
        boolean panProvided = request.panNumber() != null && !request.panNumber().isBlank();
        boolean complianceChanged = !Objects.equals(trimToNull(seller.getBusinessName()), newBusinessName)
                || !Objects.equals(seller.getBusinessType(), request.businessType())
                || panProvided
                || !Objects.equals(SellerMapper.normalizeOptionalGstin(seller.getGstin()), newGstin);

        seller.setOwnerName(request.ownerName().trim());
        seller.setShopName(request.shopName().trim());
        seller.setBusinessName(newBusinessName);
        seller.setBusinessType(request.businessType());
        seller.setDescription(trimToNull(request.description()));
        seller.setSupportEmail(normalizeEmail(request.supportEmail()));
        seller.setSupportPhone(request.supportPhone().trim());
        seller.setAddressLine1(request.addressLine1().trim());
        seller.setAddressLine2(trimToNull(request.addressLine2()));
        seller.setCity(request.city().trim());
        seller.setState(request.state().trim());
        seller.setPostalCode(request.postalCode().trim().toUpperCase(Locale.ROOT));
        seller.setServiceCities(normalizedServiceCities);

        if (panProvided) {
            seller.setPanMasked(SellerMapper.maskPan(request.panNumber()));
        }
        seller.setGstin(newGstin);

        if (seller.getUser() != null) {
            seller.getUser().setFullName(request.ownerName().trim());
            userRepository.save(seller.getUser());
        }

        if ((wasApproved && complianceChanged) || seller.getApprovalStatus() == SellerApprovalStatus.REJECTED) {
            seller.setApprovalStatus(SellerApprovalStatus.PENDING_APPROVAL);
            seller.setActive(Boolean.FALSE);
            if (wasApproved && complianceChanged) {
                log.info("Approved seller id={} modified compliance profile fields; reset to PENDING_APPROVAL and deactivated.",
                        seller.getId());
            }
        }

        Seller updated = sellerRepository.saveAndFlush(seller);
        List<SellerKycDocument> docs = kycDocumentRepository.findBySellerIdOrderByDocumentTypeAsc(updated.getId());
        return SellerMapper.toProfileResponse(updated, docs);
    }

    /**
     * Enforces that the authenticated seller holds an approved, active storefront
     * and active user account before executing operational storefront actions.
     */
    public Seller requireOperationalSeller(Long userId) {
        Seller seller = loadOwnedSeller(userId);
        if (!seller.isOperational()) {
            throw new ForbiddenOperationException(buildNonOperationalMessage(seller));
        }
        return seller;
    }

    /**
     * Resolves the authenticated seller for read-only portal views while still blocking
     * suspended sellers or deactivated user accounts.
     */
    public Seller requireReadableSeller(Long userId) {
        Seller seller = loadOwnedSeller(userId);
        if (seller.getUser() != null && !Boolean.TRUE.equals(seller.getUser().getActive())) {
            throw new ForbiddenOperationException("Your seller account is inactive.");
        }
        if (seller.getApprovalStatus() == SellerApprovalStatus.SUSPENDED) {
            throw new ForbiddenOperationException(buildNonOperationalMessage(seller));
        }
        return seller;
    }

    private Seller loadOwnedSeller(Long userId) {
        if (userId == null) {
            throw new ForbiddenOperationException("Seller authentication is required.");
        }
        return sellerRepository.findWithUserByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Seller profile not found for this account."));
    }

    private String generateUniqueSlug(String shopName) {
        String base = shopName == null ? "" : shopName.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (base.isEmpty()) {
            base = "seller-shop";
        }
        if (base.length() > MAX_SLUG_LENGTH) {
            base = base.substring(0, MAX_SLUG_LENGTH).replaceAll("-+$", "");
        }

        String candidate = base;
        for (int attempt = 2; attempt <= 20; attempt++) {
            if (!sellerRepository.existsBySlugIgnoreCase(candidate)) {
                return candidate;
            }
            String suffix = "-" + attempt;
            int maxPrefix = MAX_SLUG_LENGTH - suffix.length();
            String prefix = base.length() > maxPrefix ? base.substring(0, maxPrefix) : base;
            candidate = prefix + suffix;
        }
        return base.substring(0, Math.min(base.length(), MAX_SLUG_LENGTH - 9))
                + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private static void validatePassword(String password) {
        if (password == null || password.length() < 8) {
            throw new BadRequestException("Password must be at least 8 characters long.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_BYTES) {
            throw new BadRequestException("Password must not exceed 72 UTF-8 bytes.");
        }
        if (Character.isWhitespace(password.charAt(0))
                || Character.isWhitespace(password.charAt(password.length() - 1))) {
            throw new BadRequestException("Password must not start or end with spaces.");
        }
    }

    private static String buildNonOperationalMessage(Seller seller) {
        if (seller.getApprovalStatus() == SellerApprovalStatus.SUSPENDED) {
            return "Seller storefront is suspended and cannot perform operational actions.";
        }
        if (seller.getApprovalStatus() == SellerApprovalStatus.REJECTED) {
            return "Seller application was rejected. Update your profile or KYC documents for re-review.";
        }
        if (seller.getApprovalStatus() == SellerApprovalStatus.PENDING_APPROVAL) {
            return "Seller account is pending admin approval. Operational features unlock after verification.";
        }
        return "Seller storefront is currently inactive.";
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
