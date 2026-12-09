package com.ecommerce.mapper;

import com.ecommerce.dto.AdminSellerSummaryResponse;
import com.ecommerce.dto.SellerKycDocumentResponse;
import com.ecommerce.dto.SellerProfileResponse;
import com.ecommerce.entity.KycDocumentType;
import com.ecommerce.entity.KycVerificationStatus;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerKycDocument;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Maps between {@link Seller} / {@link SellerKycDocument} entities and sanitized API DTOs,
 * enforcing consistent PAN/reference masking and conditional GST KYC requirements.
 */
public final class SellerMapper {

    private SellerMapper() {
    }

    public static SellerProfileResponse toProfileResponse(
            Seller seller,
            List<SellerKycDocument> documents
    ) {
        List<SellerKycDocument> safeDocs = documents == null ? List.of() : documents;
        List<SellerKycDocumentResponse> docResponses = safeDocs.stream()
                .map(SellerMapper::toKycResponse)
                .toList();

        boolean gstRequired = isGstProvided(seller.getGstin());
        List<KycDocumentType> missingRequired = computeMissingOrUnverifiedDocuments(safeDocs, gstRequired, false);

        String accountEmail = seller.getUser() != null ? seller.getUser().getEmail() : null;
        boolean userActive = seller.getUser() == null || Boolean.TRUE.equals(seller.getUser().getActive());
        BigDecimal rate = (seller.getCommissionRate() != null ? seller.getCommissionRate() : BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        return new SellerProfileResponse(
                seller.getId(),
                seller.getShopName(),
                seller.getSlug(),
                seller.getOwnerName(),
                seller.getBusinessName(),
                seller.getBusinessType(),
                seller.getDescription(),
                accountEmail,
                seller.getSupportEmail(),
                seller.getSupportPhone(),
                seller.getAddressLine1(),
                seller.getAddressLine2(),
                seller.getCity(),
                seller.getState(),
                seller.getPostalCode(),
                seller.getServiceCities(),
                seller.getPanMasked(),
                seller.getGstin(),
                seller.getApprovalStatus(),
                seller.getHouseSeller(),
                seller.getActive(),
                seller.isOperational(),
                userActive,
                rate,
                seller.getRejectionReason(),
                seller.getSuspensionReason(),
                seller.getApprovedAt(),
                seller.getReviewedAt(),
                seller.getSuspendedAt(),
                seller.getCreatedAt(),
                seller.getUpdatedAt(),
                gstRequired,
                missingRequired,
                docResponses
        );
    }

    public static AdminSellerSummaryResponse toAdminSummaryResponse(
            Seller seller,
            List<SellerKycDocument> documents
    ) {
        List<SellerKycDocument> safeDocs = documents == null ? List.of() : documents;
        int verifiedCount = (int) safeDocs.stream()
                .filter(doc -> doc.getVerificationStatus() == KycVerificationStatus.VERIFIED)
                .count();
        String accountEmail = seller.getUser() != null ? seller.getUser().getEmail() : null;
        BigDecimal rate = (seller.getCommissionRate() != null ? seller.getCommissionRate() : BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        return new AdminSellerSummaryResponse(
                seller.getId(),
                seller.getShopName(),
                seller.getSlug(),
                seller.getOwnerName(),
                seller.getBusinessName(),
                seller.getBusinessType(),
                accountEmail,
                seller.getCity(),
                seller.getState(),
                seller.getApprovalStatus(),
                seller.getHouseSeller(),
                seller.getActive(),
                seller.isOperational(),
                rate,
                verifiedCount,
                safeDocs.size(),
                seller.getCreatedAt(),
                seller.getApprovedAt()
        );
    }

    public static SellerKycDocumentResponse toKycResponse(SellerKycDocument doc) {
        return new SellerKycDocumentResponse(
                doc.getId(),
                doc.getDocumentType(),
                doc.getDocumentReference(),
                doc.getContentType(),
                doc.getOriginalFilename(),
                doc.getByteSize(),
                doc.getVerificationStatus(),
                doc.getReviewNotes(),
                doc.getVerifiedAt(),
                doc.getCreatedAt(),
                doc.getUpdatedAt()
        );
    }

    public static List<KycDocumentType> requiredDocumentTypes(boolean gstRequired) {
        List<KycDocumentType> required = new ArrayList<>();
        required.add(KycDocumentType.PAN_CARD);
        required.add(KycDocumentType.BANK_PROOF);
        required.add(KycDocumentType.BUSINESS_PROOF);
        if (gstRequired) {
            required.add(KycDocumentType.GST_CERTIFICATE);
        }
        return List.copyOf(required);
    }

    public static List<KycDocumentType> computeMissingOrUnverifiedDocuments(
            List<SellerKycDocument> documents,
            boolean gstRequired,
            boolean requireVerifiedStatus
    ) {
        Map<KycDocumentType, SellerKycDocument> byType = new EnumMap<>(KycDocumentType.class);
        if (documents != null) {
            for (SellerKycDocument doc : documents) {
                if (doc != null && doc.getDocumentType() != null) {
                    byType.put(doc.getDocumentType(), doc);
                }
            }
        }

        List<KycDocumentType> missing = new ArrayList<>();
        for (KycDocumentType type : requiredDocumentTypes(gstRequired)) {
            SellerKycDocument doc = byType.get(type);
            if (doc == null) {
                missing.add(type);
            } else if (requireVerifiedStatus && doc.getVerificationStatus() != KycVerificationStatus.VERIFIED) {
                missing.add(type);
            }
        }
        return List.copyOf(missing);
    }

    public static boolean isGstProvided(String gstin) {
        return gstin != null && !gstin.isBlank();
    }

    public static String maskPan(String rawPan) {
        if (rawPan == null || rawPan.isBlank()) {
            return null;
        }
        String normalized = rawPan.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() != 10) {
            return maskDocumentReference(normalized);
        }
        return normalized.substring(0, 2) + "*****" + normalized.substring(7);
    }

    public static String normalizeOptionalGstin(String rawGstin) {
        if (rawGstin == null) {
            return null;
        }
        String trimmed = rawGstin.trim().toUpperCase(Locale.ROOT);
        return trimmed.isEmpty() ? null : trimmed;
    }

    public static String maskDocumentReference(String rawRef) {
        if (rawRef == null) {
            return null;
        }
        String trimmed = rawRef.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        String compact = trimmed.replaceAll("\\s+", "");
        if (compact.length() <= 4) {
            return compact;
        }
        int visible = Math.min(4, compact.length());
        String maskedPrefix = "X".repeat(Math.min(12, compact.length() - visible));
        return maskedPrefix + compact.substring(compact.length() - visible);
    }

    public static String normalizeServiceCities(String rawCities) {
        if (rawCities == null) {
            return null;
        }
        List<String> normalized = new ArrayList<>();
        for (String token : rawCities.split(",")) {
            String trimmed = token.trim();
            if (!trimmed.isEmpty() && !normalized.contains(trimmed)) {
                normalized.add(trimmed);
            }
        }
        return String.join(", ", normalized);
    }
}
