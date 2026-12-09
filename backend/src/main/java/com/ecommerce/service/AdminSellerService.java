package com.ecommerce.service;

import com.ecommerce.dto.AdminSellerSummaryResponse;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.SellerKycDocumentResponse;
import com.ecommerce.dto.SellerProfileResponse;
import com.ecommerce.dto.VerifyKycDocumentRequest;
import com.ecommerce.entity.KycDocumentType;
import com.ecommerce.entity.KycVerificationStatus;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.entity.SellerKycDocument;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.mapper.SellerMapper;
import com.ecommerce.repository.SellerKycDocumentRepository;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.repository.UserRepository;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrative service for seller onboarding verification, KYC approval/rejection,
 * store activation/suspension with immediate session revocation, and commission settings.
 */
@Service
@Transactional(readOnly = true)
public class AdminSellerService {

    private static final Logger log = LoggerFactory.getLogger(AdminSellerService.class);
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_SEARCH_LENGTH = 120;
    private static final BigDecimal MAX_COMMISSION_RATE = new BigDecimal("50.00");

    private final SellerRepository sellerRepository;
    private final SellerKycDocumentRepository kycDocumentRepository;
    private final UserRepository userRepository;

    public AdminSellerService(
            SellerRepository sellerRepository,
            SellerKycDocumentRepository kycDocumentRepository,
            UserRepository userRepository
    ) {
        this.sellerRepository = sellerRepository;
        this.kycDocumentRepository = kycDocumentRepository;
        this.userRepository = userRepository;
    }

    public PagedResponse<AdminSellerSummaryResponse> getSellers(
            String search,
            SellerApprovalStatus status,
            Boolean active,
            String sortDir,
            int page,
            int size
    ) {
        if (page < 0) {
            throw new BadRequestException("Page index must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
        if (search != null && search.trim().length() > MAX_SEARCH_LENGTH) {
            throw new BadRequestException("Search query must not exceed " + MAX_SEARCH_LENGTH + " characters.");
        }

        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir)
                ? Sort.Direction.ASC
                : ("desc".equalsIgnoreCase(sortDir) || sortDir == null || sortDir.isBlank())
                        ? Sort.Direction.DESC
                        : throwInvalidSortDirection(sortDir);

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(direction, "createdAt").and(Sort.by(Sort.Direction.ASC, "id"))
        );

        Specification<Seller> spec = buildFilterSpecification(search, status, active);
        Page<Seller> sellerPage = sellerRepository.findAll(spec, pageable);

        List<Long> sellerIds = sellerPage.getContent().stream().map(Seller::getId).toList();
        Map<Long, List<SellerKycDocument>> docsBySellerId = sellerIds.isEmpty()
                ? Map.of()
                : kycDocumentRepository.findBySellerIdIn(sellerIds).stream()
                        .collect(Collectors.groupingBy(doc -> doc.getSeller().getId()));

        Page<AdminSellerSummaryResponse> mapped = sellerPage.map(seller ->
                SellerMapper.toAdminSummaryResponse(
                        seller,
                        docsBySellerId.getOrDefault(seller.getId(), List.of())
                )
        );
        return PagedResponse.from(mapped);
    }

    public SellerProfileResponse getSellerDetails(Long sellerId) {
        Seller seller = findSellerOrThrow(sellerId);
        List<SellerKycDocument> docs = kycDocumentRepository.findBySellerIdOrderByDocumentTypeAsc(sellerId);
        return SellerMapper.toProfileResponse(seller, docs);
    }

    @Transactional
    public SellerKycDocumentResponse verifyKycDocument(
            Long sellerId,
            Long docId,
            String adminEmail,
            VerifyKycDocumentRequest request
    ) {
        Seller seller = findSellerOrThrow(sellerId);
        SellerKycDocument doc = kycDocumentRepository.findByIdAndSellerId(docId, seller.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "KYC document id=" + docId + " not found for seller id=" + sellerId
                ));

        if (request.status() == KycVerificationStatus.PENDING) {
            throw new BadRequestException("Admin verification status must be VERIFIED or REJECTED.");
        }
        String trimmedNotes = trimToNull(request.reviewNotes());
        if (request.status() == KycVerificationStatus.REJECTED && trimmedNotes == null) {
            throw new BadRequestException("Please provide review notes when rejecting a KYC document.");
        }

        User admin = loadAdminActor(adminEmail);
        doc.setVerificationStatus(request.status());
        doc.setReviewNotes(trimmedNotes);
        doc.setVerifiedByAdmin(admin);
        doc.setVerifiedAt(Instant.now());

        SellerKycDocument saved = kycDocumentRepository.saveAndFlush(doc);
        if (request.status() == KycVerificationStatus.REJECTED) {
            boolean gstRequired = SellerMapper.isGstProvided(seller.getGstin());
            boolean isRequiredType = SellerMapper.requiredDocumentTypes(gstRequired).contains(saved.getDocumentType());
            if (isRequiredType
                    && !Boolean.TRUE.equals(seller.getHouseSeller())
                    && (seller.getApprovalStatus() == SellerApprovalStatus.APPROVED || Boolean.TRUE.equals(seller.getActive()))) {
                seller.setActive(Boolean.FALSE);
                seller.setReviewedByAdmin(admin);
                seller.setReviewedAt(Instant.now());
                sellerRepository.saveAndFlush(seller);
                log.info("Admin id={} deactivated approved seller id={} because required KYC document type={} was rejected.",
                        admin != null ? admin.getId() : null, seller.getId(), saved.getDocumentType());
            }
        }
        log.info("Admin id={} updated KYC doc id={} for seller id={} to status={}.",
                admin != null ? admin.getId() : null, saved.getId(), seller.getId(), saved.getVerificationStatus());
        return SellerMapper.toKycResponse(saved);
    }

    @Transactional
    public SellerProfileResponse approveSeller(
            Long sellerId,
            String adminEmail,
            BigDecimal optionalCommissionRate
    ) {
        Seller seller = findSellerOrThrow(sellerId);
        guardNotHouseSellerAction(seller, "re-approved");

        if (seller.getApprovalStatus() == SellerApprovalStatus.SUSPENDED) {
            throw new BadRequestException("Suspended seller must be reactivated using the activate action.");
        }

        List<SellerKycDocument> docs = kycDocumentRepository.findBySellerIdOrderByDocumentTypeAsc(seller.getId());
        boolean gstRequired = SellerMapper.isGstProvided(seller.getGstin());
        List<KycDocumentType> missingOrUnverified =
                SellerMapper.computeMissingOrUnverifiedDocuments(docs, gstRequired, true);
        if (!missingOrUnverified.isEmpty()) {
            String missingNames = missingOrUnverified.stream()
                    .map(KycDocumentType::name)
                    .collect(Collectors.joining(", "));
            throw new BadRequestException(
                    "Cannot approve seller until all required KYC documents are uploaded and verified: " + missingNames + "."
            );
        }

        User admin = loadAdminActor(adminEmail);
        Instant now = Instant.now();

        if (optionalCommissionRate != null) {
            seller.setCommissionRate(validateAndScaleCommission(optionalCommissionRate));
        } else if (seller.getCommissionRate() == null) {
            seller.setCommissionRate(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        }

        seller.setApprovalStatus(SellerApprovalStatus.APPROVED);
        seller.setActive(Boolean.TRUE);
        seller.setRejectionReason(null);
        seller.setSuspensionReason(null);
        seller.setSuspendedAt(null);
        if (seller.getApprovedAt() == null) {
            seller.setApprovedAt(now);
        }
        seller.setReviewedByAdmin(admin);
        seller.setReviewedAt(now);

        if (seller.getUser() != null && !Boolean.TRUE.equals(seller.getUser().getActive())) {
            seller.getUser().setActive(Boolean.TRUE);
            userRepository.save(seller.getUser());
        }

        Seller saved = sellerRepository.saveAndFlush(seller);
        log.info("Admin id={} approved seller id={} (slug={}).",
                admin != null ? admin.getId() : null, saved.getId(), saved.getSlug());
        return SellerMapper.toProfileResponse(saved, docs);
    }

    @Transactional
    public SellerProfileResponse rejectSeller(Long sellerId, String adminEmail, String reason) {
        Seller seller = findSellerOrThrow(sellerId);
        guardNotHouseSellerAction(seller, "rejected");

        String trimmedReason = trimToNull(reason);
        if (trimmedReason == null || trimmedReason.length() < 5) {
            throw new BadRequestException("A clear rejection reason (at least 5 characters) is required.");
        }

        User admin = loadAdminActor(adminEmail);
        Instant now = Instant.now();
        seller.setApprovalStatus(SellerApprovalStatus.REJECTED);
        seller.setActive(Boolean.FALSE);
        seller.setRejectionReason(trimmedReason);
        seller.setReviewedByAdmin(admin);
        seller.setReviewedAt(now);

        Seller saved = sellerRepository.saveAndFlush(seller);
        List<SellerKycDocument> docs = kycDocumentRepository.findBySellerIdOrderByDocumentTypeAsc(saved.getId());
        log.info("Admin id={} rejected seller id={} (slug={}).",
                admin != null ? admin.getId() : null, saved.getId(), saved.getSlug());
        return SellerMapper.toProfileResponse(saved, docs);
    }

    @Transactional
    public SellerProfileResponse suspendSeller(Long sellerId, String adminEmail, String reason) {
        Seller seller = findSellerOrThrow(sellerId);
        guardNotHouseSellerAction(seller, "suspended");

        String trimmedReason = trimToNull(reason);
        if (trimmedReason == null || trimmedReason.length() < 5) {
            throw new BadRequestException("A clear suspension reason (at least 5 characters) is required.");
        }

        User admin = loadAdminActor(adminEmail);
        Instant now = Instant.now();
        seller.setApprovalStatus(SellerApprovalStatus.SUSPENDED);
        seller.setActive(Boolean.FALSE);
        seller.setSuspensionReason(trimmedReason);
        seller.setSuspendedAt(now);
        seller.setReviewedByAdmin(admin);
        seller.setReviewedAt(now);

        User sellerUser = seller.getUser();
        if (sellerUser != null) {
            sellerUser.setActive(Boolean.FALSE);
            sellerUser.incrementTokenVersion();
            userRepository.saveAndFlush(sellerUser);
        }

        Seller saved = sellerRepository.saveAndFlush(seller);
        List<SellerKycDocument> docs = kycDocumentRepository.findBySellerIdOrderByDocumentTypeAsc(saved.getId());
        log.info("Admin id={} suspended seller id={} (slug={}) and incremented user tokenVersion.",
                admin != null ? admin.getId() : null, saved.getId(), saved.getSlug());
        return SellerMapper.toProfileResponse(saved, docs);
    }

    @Transactional
    public SellerProfileResponse activateSeller(Long sellerId, String adminEmail) {
        Seller seller = findSellerOrThrow(sellerId);
        guardNotHouseSellerAction(seller, "modified");

        if (seller.getApprovalStatus() == SellerApprovalStatus.PENDING_APPROVAL
                || seller.getApprovalStatus() == SellerApprovalStatus.REJECTED) {
            throw new BadRequestException(
                    "Pending or rejected sellers must be approved through the verification approval action."
            );
        }

        List<SellerKycDocument> docs = kycDocumentRepository.findBySellerIdOrderByDocumentTypeAsc(seller.getId());
        boolean gstRequired = SellerMapper.isGstProvided(seller.getGstin());
        List<KycDocumentType> missingOrUnverified =
                SellerMapper.computeMissingOrUnverifiedDocuments(docs, gstRequired, true);
        if (!missingOrUnverified.isEmpty()) {
            throw new BadRequestException(
                    "Cannot activate seller while required KYC documents remain missing or unverified."
            );
        }

        User admin = loadAdminActor(adminEmail);
        Instant now = Instant.now();
        seller.setApprovalStatus(SellerApprovalStatus.APPROVED);
        seller.setActive(Boolean.TRUE);
        seller.setSuspensionReason(null);
        seller.setSuspendedAt(null);
        seller.setReviewedByAdmin(admin);
        seller.setReviewedAt(now);
        if (seller.getApprovedAt() == null) {
            seller.setApprovedAt(now);
        }

        User sellerUser = seller.getUser();
        if (sellerUser != null) {
            sellerUser.setActive(Boolean.TRUE);
            userRepository.saveAndFlush(sellerUser);
        }

        Seller saved = sellerRepository.saveAndFlush(seller);
        log.info("Admin id={} activated seller id={} (slug={}).",
                admin != null ? admin.getId() : null, saved.getId(), saved.getSlug());
        return SellerMapper.toProfileResponse(saved, docs);
    }

    @Transactional
    public SellerProfileResponse deactivateSeller(Long sellerId, String adminEmail) {
        Seller seller = findSellerOrThrow(sellerId);
        guardNotHouseSellerAction(seller, "deactivated");

        if (seller.getApprovalStatus() != SellerApprovalStatus.APPROVED) {
            throw new BadRequestException("Only approved sellers can be deactivated.");
        }

        User admin = loadAdminActor(adminEmail);
        seller.setActive(Boolean.FALSE);
        seller.setReviewedByAdmin(admin);
        seller.setReviewedAt(Instant.now());

        Seller saved = sellerRepository.saveAndFlush(seller);
        List<SellerKycDocument> docs = kycDocumentRepository.findBySellerIdOrderByDocumentTypeAsc(saved.getId());
        log.info("Admin id={} deactivated storefront for seller id={} (slug={}).",
                admin != null ? admin.getId() : null, saved.getId(), saved.getSlug());
        return SellerMapper.toProfileResponse(saved, docs);
    }

    @Transactional
    public SellerProfileResponse updateCommissionRate(
            Long sellerId,
            String adminEmail,
            BigDecimal commissionRate
    ) {
        Seller seller = findSellerOrThrow(sellerId);
        guardNotHouseSellerAction(seller, "updated for commission");
        BigDecimal scaled = validateAndScaleCommission(commissionRate);
        User admin = loadAdminActor(adminEmail);

        seller.setCommissionRate(scaled);
        seller.setReviewedByAdmin(admin);
        seller.setReviewedAt(Instant.now());

        Seller saved = sellerRepository.saveAndFlush(seller);
        List<SellerKycDocument> docs = kycDocumentRepository.findBySellerIdOrderByDocumentTypeAsc(saved.getId());
        log.info("Admin id={} set commissionRate={}% on seller id={}.",
                admin != null ? admin.getId() : null, scaled, saved.getId());
        return SellerMapper.toProfileResponse(saved, docs);
    }

    private Seller findSellerOrThrow(Long sellerId) {
        if (sellerId == null || sellerId <= 0) {
            throw new BadRequestException("Seller ID must be a positive number.");
        }
        return sellerRepository.findWithUserById(sellerId)
                .orElseThrow(() -> new ResourceNotFoundException("Seller not found with id: " + sellerId));
    }

    private User loadAdminActor(String adminEmail) {
        if (adminEmail == null || adminEmail.isBlank()) {
            return null;
        }
        return userRepository.findByEmailIgnoreCase(adminEmail.trim().toLowerCase(Locale.ROOT)).orElse(null);
    }

    private static void guardNotHouseSellerAction(Seller seller, String verb) {
        if (Boolean.TRUE.equals(seller.getHouseSeller())) {
            throw new BadRequestException(
                    "Default house seller '" + Seller.HOUSE_SELLER_NAME + "' cannot be " + verb + "."
            );
        }
    }

    private static BigDecimal validateAndScaleCommission(BigDecimal rate) {
        if (rate == null || rate.compareTo(BigDecimal.ZERO) < 0 || rate.compareTo(MAX_COMMISSION_RATE) > 0) {
            throw new BadRequestException("Commission rate must be between 0.00% and 50.00%.");
        }
        return rate.setScale(2, RoundingMode.HALF_UP);
    }

    private static Specification<Seller> buildFilterSpecification(
            String search,
            SellerApprovalStatus status,
            Boolean active
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (status != null) {
                predicates.add(cb.equal(root.get("approvalStatus"), status));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + ProductService.escapeLikePattern(search.trim().toLowerCase(Locale.ROOT)) + "%";
                var userJoin = root.join("user", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("shopName")), pattern, '\\'),
                        cb.like(cb.lower(root.get("ownerName")), pattern, '\\'),
                        cb.like(cb.lower(root.get("businessName")), pattern, '\\'),
                        cb.like(cb.lower(root.get("city")), pattern, '\\'),
                        cb.like(cb.lower(root.get("slug")), pattern, '\\'),
                        cb.like(cb.lower(userJoin.get("email")), pattern, '\\')
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static Sort.Direction throwInvalidSortDirection(String sortDir) {
        throw new BadRequestException("Unsupported sortDir value: " + sortDir + ". Use 'asc' or 'desc'.");
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
