package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.dto.SellerKycDocumentResponse;
import com.ecommerce.dto.SellerProfileResponse;
import com.ecommerce.dto.SellerProfileUpdateRequest;
import com.ecommerce.dto.SellerRegisterRequest;
import com.ecommerce.dto.VerifyKycDocumentRequest;
import com.ecommerce.entity.BusinessType;
import com.ecommerce.entity.KycDocumentType;
import com.ecommerce.entity.KycVerificationStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.entity.SellerKycDocument;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.repository.SellerKycDocumentRepository;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.security.JwtService;
import com.ecommerce.service.SellerAccountService.SellerAuthResult;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class SellerAccountAndAdminServiceTest {

    private UserRepository userRepository;
    private SellerRepository sellerRepository;
    private SellerKycDocumentRepository kycDocumentRepository;
    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private SellerAccountService sellerAccountService;
    private AdminSellerService adminSellerService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        sellerRepository = mock(SellerRepository.class);
        kycDocumentRepository = mock(SellerKycDocumentRepository.class);
        passwordEncoder = new BCryptPasswordEncoder(4);
        jwtService = new JwtService(
                "0123456789abcdef0123456789abcdef0123456789abcdef",
                86400,
                "shopsphere_jwt",
                false,
                "Lax",
                true
        );
        sellerAccountService = new SellerAccountService(
                userRepository,
                sellerRepository,
                kycDocumentRepository,
                passwordEncoder,
                jwtService
        );
        adminSellerService = new AdminSellerService(
                sellerRepository,
                kycDocumentRepository,
                userRepository
        );
    }

    @Test
    void registerSellerAssignsSellerRoleMasksPanNormalizesCitiesAndDefaultsZeroCommissionPending() {
        when(userRepository.existsByEmailIgnoreCase("meera@pollachitraders.in")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User user = inv.getArgument(0);
            user.setId(41L);
            return user;
        });
        when(sellerRepository.existsBySlugIgnoreCase("kovai-naturals")).thenReturn(false);
        when(sellerRepository.saveAndFlush(any(Seller.class))).thenAnswer(inv -> {
            Seller seller = inv.getArgument(0);
            seller.setId(88L);
            return seller;
        });

        SellerRegisterRequest request = new SellerRegisterRequest(
                "Meera Sundaram",
                "Meera@PollachiTraders.in ",
                "+91 9842211000",
                "StrongSeller!2026",
                "Kovai Naturals",
                "Kovai Naturals Proprietorship",
                BusinessType.PROPRIETORSHIP,
                "Fresh regional farm groceries",
                null,
                null,
                "45 Raja Mill Road",
                null,
                "Pollachi",
                "Tamil Nadu",
                "642001",
                "Pollachi, Coimbatore, Pollachi",
                "abcde1234f",
                ""
        );

        SellerAuthResult result = sellerAccountService.registerSeller(request);

        assertThat(result.token()).isNotBlank();
        assertThat(result.response().user().role()).isEqualTo(Role.SELLER);
        SellerProfileResponse profile = result.response().seller();
        assertThat(profile.id()).isEqualTo(88L);
        assertThat(profile.slug()).isEqualTo("kovai-naturals");
        assertThat(profile.panMasked()).isEqualTo("AB*****34F");
        assertThat(profile.gstin()).isNull();
        assertThat(profile.gstRequired()).isFalse();
        assertThat(profile.serviceCities()).isEqualTo("Pollachi, Coimbatore");
        assertThat(profile.approvalStatus()).isEqualTo(SellerApprovalStatus.PENDING_APPROVAL);
        assertThat(profile.active()).isFalse();
        assertThat(profile.operational()).isFalse();
        assertThat(profile.commissionRate()).isEqualByComparingTo("0.00");
        assertThat(profile.missingRequiredDocuments())
                .containsExactly(KycDocumentType.PAN_CARD, KycDocumentType.BANK_PROOF, KycDocumentType.BUSINESS_PROOF);
    }

    @Test
    void registerSellerRejectsDuplicateEmailAndSuspendedSellerCannotUpdateProfile() {
        when(userRepository.existsByEmailIgnoreCase("dup@shop.in")).thenReturn(true);
        SellerRegisterRequest duplicateRequest = new SellerRegisterRequest(
                "Owner Name",
                "dup@shop.in",
                "+91 9842211000",
                "StrongSeller!2026",
                "Shop Name",
                "Legal Business Name",
                BusinessType.INDIVIDUAL,
                null,
                null,
                null,
                "1 Main Road",
                null,
                "Coimbatore",
                "Tamil Nadu",
                "641001",
                "Coimbatore",
                "ABCDE1234F",
                null
        );
        assertThatThrownBy(() -> sellerAccountService.registerSeller(duplicateRequest))
                .isInstanceOf(DuplicateResourceException.class);

        Seller suspended = sampleSeller(22L, 91L, SellerApprovalStatus.SUSPENDED, false, null);
        when(sellerRepository.findWithUserByUserId(91L)).thenReturn(Optional.of(suspended));

        assertThatThrownBy(() -> sellerAccountService.requireOperationalSeller(91L))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("suspended");

        SellerProfileUpdateRequest updateRequest = new SellerProfileUpdateRequest(
                "Updated Owner",
                "Updated Shop",
                "Updated Legal",
                BusinessType.LLP,
                null,
                "support@shop.in",
                "+91 9842211000",
                "20 Market Street",
                null,
                "Coimbatore",
                "Tamil Nadu",
                "641002",
                "Coimbatore",
                null,
                null
        );
        assertThatThrownBy(() -> sellerAccountService.updateAuthenticatedSellerProfile(91L, updateRequest))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void adminApprovalEnforcesVerifiedKycAndConditionalGstAndSuspensionRevokesSessions() {
        Seller sellerWithoutGst = sampleSeller(15L, 55L, SellerApprovalStatus.PENDING_APPROVAL, false, null);
        SellerKycDocument panDoc = sampleKyc(101L, sellerWithoutGst, KycDocumentType.PAN_CARD, KycVerificationStatus.VERIFIED);
        SellerKycDocument bankDoc = sampleKyc(102L, sellerWithoutGst, KycDocumentType.BANK_PROOF, KycVerificationStatus.VERIFIED);
        SellerKycDocument bizDoc = sampleKyc(103L, sellerWithoutGst, KycDocumentType.BUSINESS_PROOF, KycVerificationStatus.PENDING);

        User adminUser = new User();
        adminUser.setId(1L);
        adminUser.setEmail("admin@shopsphere.test");
        adminUser.setRole(Role.ADMIN);

        when(sellerRepository.findWithUserById(15L)).thenReturn(Optional.of(sellerWithoutGst));
        when(userRepository.findByEmailIgnoreCase("admin@shopsphere.test")).thenReturn(Optional.of(adminUser));
        when(kycDocumentRepository.findByIdAndSellerId(103L, 15L)).thenReturn(Optional.of(bizDoc));
        when(kycDocumentRepository.saveAndFlush(any(SellerKycDocument.class))).thenAnswer(inv -> inv.getArgument(0));
        when(sellerRepository.saveAndFlush(any(Seller.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        // Missing verified BUSINESS_PROOF blocks approval
        when(kycDocumentRepository.findBySellerIdOrderByDocumentTypeAsc(15L))
                .thenReturn(List.of(panDoc, bankDoc, bizDoc));
        assertThatThrownBy(() -> adminSellerService.approveSeller(15L, "admin@shopsphere.test", null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("BUSINESS_PROOF");

        // Admin verifies BUSINESS_PROOF -> seller WITHOUT GSTIN can be approved cleanly without GST_CERTIFICATE
        SellerKycDocumentResponse verifiedBiz = adminSellerService.verifyKycDocument(
                15L, 103L, "admin@shopsphere.test", new VerifyKycDocumentRequest(KycVerificationStatus.VERIFIED, "Valid license")
        );
        assertThat(verifiedBiz.verificationStatus()).isEqualTo(KycVerificationStatus.VERIFIED);

        SellerProfileResponse approved = adminSellerService.approveSeller(
                15L, "admin@shopsphere.test", new BigDecimal("5.50")
        );
        assertThat(approved.approvalStatus()).isEqualTo(SellerApprovalStatus.APPROVED);
        assertThat(approved.active()).isTrue();
        assertThat(approved.operational()).isTrue();
        assertThat(approved.commissionRate()).isEqualByComparingTo("5.50");

        // Seller WITH GSTIN must upload & verify GST_CERTIFICATE before approval
        Seller sellerWithGst = sampleSeller(16L, 56L, SellerApprovalStatus.PENDING_APPROVAL, false, "33ABCDE1234F1Z5");
        when(sellerRepository.findWithUserById(16L)).thenReturn(Optional.of(sellerWithGst));
        when(kycDocumentRepository.findBySellerIdOrderByDocumentTypeAsc(16L)).thenReturn(List.of(
                sampleKyc(201L, sellerWithGst, KycDocumentType.PAN_CARD, KycVerificationStatus.VERIFIED),
                sampleKyc(202L, sellerWithGst, KycDocumentType.BANK_PROOF, KycVerificationStatus.VERIFIED),
                sampleKyc(203L, sellerWithGst, KycDocumentType.BUSINESS_PROOF, KycVerificationStatus.VERIFIED)
        ));
        assertThatThrownBy(() -> adminSellerService.approveSeller(16L, "admin@shopsphere.test", null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("GST_CERTIFICATE");

        // Suspending approved seller increments user.tokenVersion() & disables user account immediately
        long beforeVersion = sellerWithoutGst.getUser().getTokenVersion();
        SellerProfileResponse suspended = adminSellerService.suspendSeller(
                15L, "admin@shopsphere.test", "Repeated delayed dispatch complaints"
        );
        assertThat(suspended.approvalStatus()).isEqualTo(SellerApprovalStatus.SUSPENDED);
        assertThat(suspended.active()).isFalse();
        assertThat(suspended.operational()).isFalse();
        assertThat(suspended.userActive()).isFalse();
        assertThat(sellerWithoutGst.getUser().getTokenVersion()).isEqualTo(beforeVersion + 1L);
        verify(userRepository).saveAndFlush(sellerWithoutGst.getUser());
    }

    @Test
    void defaultHouseSellerCannotBeRejectedSuspendedOrDeactivated() {
        Seller houseSeller = sampleSeller(1L, null, SellerApprovalStatus.APPROVED, true, null);
        houseSeller.setHouseSeller(true);
        houseSeller.setShopName(Seller.HOUSE_SELLER_NAME);
        houseSeller.setSlug(Seller.HOUSE_SELLER_SLUG);

        when(sellerRepository.findWithUserById(1L)).thenReturn(Optional.of(houseSeller));

        assertThatThrownBy(() -> adminSellerService.rejectSeller(1L, "admin@shopsphere.test", "Invalid reject attempt"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining(Seller.HOUSE_SELLER_NAME);

        assertThatThrownBy(() -> adminSellerService.suspendSeller(1L, "admin@shopsphere.test", "Invalid suspend attempt"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining(Seller.HOUSE_SELLER_NAME);

        assertThatThrownBy(() -> adminSellerService.deactivateSeller(1L, "admin@shopsphere.test"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining(Seller.HOUSE_SELLER_NAME);

        assertThatThrownBy(() -> adminSellerService.updateCommissionRate(1L, "admin@shopsphere.test", new BigDecimal("5.00")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining(Seller.HOUSE_SELLER_NAME);
    }

    @Test
    void approvedSellerComplianceProfileChangeForcesReverificationWhileOperationalContactUpdateKeepsApproval() {
        Seller approved = sampleSeller(45L, 75L, SellerApprovalStatus.APPROVED, true, null);
        when(sellerRepository.findWithUserByUserId(75L)).thenReturn(Optional.of(approved));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(sellerRepository.saveAndFlush(any(Seller.class))).thenAnswer(inv -> inv.getArgument(0));
        when(kycDocumentRepository.findBySellerIdOrderByDocumentTypeAsc(45L)).thenReturn(List.of());

        // Non-compliance update (support contact & description only, blank PAN, unchanged business/gstin) stays approved
        SellerProfileResponse minorUpdate = sellerAccountService.updateAuthenticatedSellerProfile(
                75L,
                new SellerProfileUpdateRequest(
                        "Karthik Raja",
                        "Pollachi Silk House",
                        "Pollachi Silk House Pvt Ltd",
                        BusinessType.PRIVATE_LIMITED,
                        "Updated holiday hours",
                        "helpdesk@pollachisilk.in",
                        "+91 9842200099",
                        "10 Bazaar Street",
                        null,
                        "Pollachi",
                        "Tamil Nadu",
                        "642001",
                        "Pollachi, Coimbatore",
                        "",
                        null
                )
        );
        assertThat(minorUpdate.approvalStatus()).isEqualTo(SellerApprovalStatus.APPROVED);
        assertThat(minorUpdate.active()).isTrue();
        assertThat(minorUpdate.operational()).isTrue();

        // Compliance change (business name + newly added GSTIN) resets APPROVED -> PENDING_APPROVAL and active=false
        SellerProfileResponse complianceUpdate = sellerAccountService.updateAuthenticatedSellerProfile(
                75L,
                new SellerProfileUpdateRequest(
                        "Karthik Raja",
                        "Pollachi Silk House",
                        "Pollachi Heritage Looms Pvt Ltd",
                        BusinessType.PRIVATE_LIMITED,
                        "Updated holiday hours",
                        "helpdesk@pollachisilk.in",
                        "+91 9842200099",
                        "10 Bazaar Street",
                        null,
                        "Pollachi",
                        "Tamil Nadu",
                        "642001",
                        "Pollachi, Coimbatore",
                        "",
                        "33ABCDE1234F1Z5"
                )
        );
        assertThat(complianceUpdate.approvalStatus()).isEqualTo(SellerApprovalStatus.PENDING_APPROVAL);
        assertThat(complianceUpdate.active()).isFalse();
        assertThat(complianceUpdate.operational()).isFalse();
        assertThat(complianceUpdate.gstRequired()).isTrue();
    }

    @Test
    void adminRejectingRequiredKycDocumentImmediatelyDeactivatesApprovedSeller() {
        Seller approved = sampleSeller(61L, 81L, SellerApprovalStatus.APPROVED, true, null);
        SellerKycDocument panDoc = sampleKyc(301L, approved, KycDocumentType.PAN_CARD, KycVerificationStatus.VERIFIED);
        SellerKycDocument bankDoc = sampleKyc(302L, approved, KycDocumentType.BANK_PROOF, KycVerificationStatus.VERIFIED);
        SellerKycDocument bizDoc = sampleKyc(303L, approved, KycDocumentType.BUSINESS_PROOF, KycVerificationStatus.VERIFIED);

        User adminUser = new User();
        adminUser.setId(1L);
        adminUser.setEmail("admin@shopsphere.test");
        adminUser.setRole(Role.ADMIN);

        when(sellerRepository.findWithUserById(61L)).thenReturn(Optional.of(approved));
        when(userRepository.findByEmailIgnoreCase("admin@shopsphere.test")).thenReturn(Optional.of(adminUser));
        when(kycDocumentRepository.findByIdAndSellerId(301L, 61L)).thenReturn(Optional.of(panDoc));
        when(kycDocumentRepository.saveAndFlush(any(SellerKycDocument.class))).thenAnswer(inv -> inv.getArgument(0));
        when(sellerRepository.saveAndFlush(any(Seller.class))).thenAnswer(inv -> inv.getArgument(0));
        when(kycDocumentRepository.findBySellerIdOrderByDocumentTypeAsc(61L))
                .thenReturn(List.of(panDoc, bankDoc, bizDoc));

        SellerKycDocumentResponse rejectedDoc = adminSellerService.verifyKycDocument(
                61L,
                301L,
                "admin@shopsphere.test",
                new VerifyKycDocumentRequest(KycVerificationStatus.REJECTED, "PAN details illegible on audit")
        );
        assertThat(rejectedDoc.verificationStatus()).isEqualTo(KycVerificationStatus.REJECTED);
        assertThat(approved.getActive()).isFalse();
        assertThat(approved.isOperational()).isFalse();

        assertThatThrownBy(() -> adminSellerService.activateSeller(61L, "admin@shopsphere.test"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("required KYC documents remain missing or unverified");
    }

    private static Seller sampleSeller(
            Long sellerId,
            Long userId,
            SellerApprovalStatus status,
            boolean active,
            String gstin
    ) {
        Seller seller = new Seller();
        seller.setId(sellerId);
        seller.setShopName("Pollachi Silk House");
        seller.setSlug("pollachi-silk-house-" + sellerId);
        seller.setOwnerName("Karthik Raja");
        seller.setBusinessName("Pollachi Silk House Pvt Ltd");
        seller.setBusinessType(BusinessType.PRIVATE_LIMITED);
        seller.setSupportEmail("care@pollachisilk.in");
        seller.setSupportPhone("+91 9842200011");
        seller.setAddressLine1("10 Bazaar Street");
        seller.setCity("Pollachi");
        seller.setState("Tamil Nadu");
        seller.setPostalCode("642001");
        seller.setServiceCities("Pollachi, Coimbatore");
        seller.setPanMasked("AB*****34F");
        seller.setGstin(gstin);
        seller.setApprovalStatus(status);
        seller.setActive(active);
        seller.setHouseSeller(false);
        seller.setCommissionRate(new BigDecimal("0.00"));
        if (userId != null) {
            User user = new User();
            user.setId(userId);
            user.setFullName("Karthik Raja");
            user.setEmail("seller" + userId + "@pollachisilk.in");
            user.setRole(Role.SELLER);
            user.setActive(true);
            user.setTokenVersion(1L);
            seller.setUser(user);
        }
        return seller;
    }

    private static SellerKycDocument sampleKyc(
            Long docId,
            Seller seller,
            KycDocumentType type,
            KycVerificationStatus status
    ) {
        SellerKycDocument doc = new SellerKycDocument();
        doc.setId(docId);
        doc.setSeller(seller);
        doc.setDocumentType(type);
        doc.setStoragePublicId("shopsphere/seller-kyc/seller-" + seller.getId() + "/doc_" + docId);
        doc.setStorageResourceType("raw");
        doc.setContentType("application/pdf");
        doc.setOriginalFilename(type.name().toLowerCase() + ".pdf");
        doc.setByteSize(1024L);
        doc.setVerificationStatus(status);
        return doc;
    }
}
