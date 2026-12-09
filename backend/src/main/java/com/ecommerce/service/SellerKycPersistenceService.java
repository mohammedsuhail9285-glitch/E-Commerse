package com.ecommerce.service;

import com.ecommerce.entity.KycDocumentType;
import com.ecommerce.entity.KycVerificationStatus;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.entity.SellerKycDocument;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.mapper.SellerMapper;
import com.ecommerce.repository.SellerKycDocumentRepository;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.service.KycDocumentStorageGateway.StoredPrivateDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional persistence coordinator for private seller KYC documents, isolating
 * cloud I/O from database commits so failures leave no orphaned database state.
 */
@Service
public class SellerKycPersistenceService {

    private static final Logger log = LoggerFactory.getLogger(SellerKycPersistenceService.class);

    private final SellerRepository sellerRepository;
    private final SellerKycDocumentRepository kycDocumentRepository;

    public SellerKycPersistenceService(
            SellerRepository sellerRepository,
            SellerKycDocumentRepository kycDocumentRepository
    ) {
        this.sellerRepository = sellerRepository;
        this.kycDocumentRepository = kycDocumentRepository;
    }

    public record SaveKycOutcome(SellerKycDocument saved, String replacedPublicId, String replacedResourceType) {
    }

    public record DeleteKycOutcome(String deletedPublicId, String deletedResourceType, Long sellerId, KycDocumentType documentType) {
    }

    @Transactional(readOnly = true)
    public Seller loadSellerForKycUpload(Long userId) {
        Seller seller = sellerRepository.findWithUserByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Seller profile not found for this account."));
        if (seller.getApprovalStatus() == SellerApprovalStatus.SUSPENDED) {
            throw new ForbiddenOperationException("Suspended seller accounts cannot modify KYC documents.");
        }
        return seller;
    }

    @Transactional
    public SaveKycOutcome saveUploadedDocument(
            Long userId,
            KycDocumentType documentType,
            String maskedReference,
            String contentType,
            String originalFilename,
            StoredPrivateDocument stored
    ) {
        Seller seller = loadSellerForKycUpload(userId);
        SellerKycDocument existingDoc = kycDocumentRepository
                .findBySellerIdAndDocumentType(seller.getId(), documentType)
                .orElse(null);

        boolean wasApproved = seller.getApprovalStatus() == SellerApprovalStatus.APPROVED;
        boolean wasVerifiedDoc = existingDoc != null
                && existingDoc.getVerificationStatus() == KycVerificationStatus.VERIFIED;
        boolean gstRequired = SellerMapper.isGstProvided(seller.getGstin());
        boolean isRequiredType = SellerMapper.requiredDocumentTypes(gstRequired).contains(documentType);

        SellerKycDocument doc = existingDoc != null ? existingDoc : new SellerKycDocument();
        String oldPublicId = doc.getId() != null ? doc.getStoragePublicId() : null;
        String oldResourceType = doc.getId() != null ? doc.getStorageResourceType() : null;

        doc.setSeller(seller);
        doc.setDocumentType(documentType);
        doc.setDocumentReference(maskedReference);
        doc.setStoragePublicId(stored.storagePublicId());
        doc.setStorageResourceType(stored.storageResourceType());
        doc.setContentType(contentType);
        doc.setOriginalFilename(originalFilename);
        doc.setByteSize(stored.byteSize());
        doc.setVerificationStatus(KycVerificationStatus.PENDING);
        doc.setReviewNotes(null);
        doc.setVerifiedByAdmin(null);
        doc.setVerifiedAt(null);

        if ((wasApproved && (wasVerifiedDoc || isRequiredType))
                || seller.getApprovalStatus() == SellerApprovalStatus.REJECTED) {
            seller.setApprovalStatus(SellerApprovalStatus.PENDING_APPROVAL);
            seller.setActive(Boolean.FALSE);
            sellerRepository.save(seller);
            if (wasApproved) {
                log.info("Approved seller id={} replaced KYC document type={}; deactivated and reset to PENDING_APPROVAL.",
                        seller.getId(), documentType);
            }
        }

        SellerKycDocument saved = kycDocumentRepository.saveAndFlush(doc);
        return new SaveKycOutcome(saved, oldPublicId, oldResourceType);
    }

    @Transactional(readOnly = true)
    public SellerKycDocument loadDocumentOwnedBySeller(Long userId, Long docId) {
        Seller seller = sellerRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Seller profile not found for this account."));
        SellerKycDocument doc = kycDocumentRepository.findById(docId)
                .orElseThrow(() -> new ResourceNotFoundException("KYC document not found with id: " + docId));
        if (!doc.getSeller().getId().equals(seller.getId())) {
            throw new ForbiddenOperationException("You do not have permission to access this KYC document.");
        }
        return doc;
    }

    @Transactional(readOnly = true)
    public SellerKycDocument loadDocumentForAdmin(Long sellerId, Long docId) {
        return kycDocumentRepository.findByIdAndSellerId(docId, sellerId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "KYC document id=" + docId + " not found for seller id=" + sellerId
                ));
    }

    @Transactional
    public DeleteKycOutcome deleteDocumentOwnedBySeller(Long userId, Long docId) {
        Seller seller = sellerRepository.findWithUserByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Seller profile not found for this account."));
        if (seller.getApprovalStatus() == SellerApprovalStatus.SUSPENDED) {
            throw new ForbiddenOperationException("Suspended seller accounts cannot delete KYC documents.");
        }
        SellerKycDocument doc = kycDocumentRepository.findById(docId)
                .orElseThrow(() -> new ResourceNotFoundException("KYC document not found with id: " + docId));
        if (!doc.getSeller().getId().equals(seller.getId())) {
            throw new ForbiddenOperationException("You do not have permission to delete this KYC document.");
        }
        boolean isRequiredType = SellerMapper.requiredDocumentTypes(
                SellerMapper.isGstProvided(seller.getGstin())
        ).contains(doc.getDocumentType());
        if (seller.getApprovalStatus() == SellerApprovalStatus.APPROVED
                && (doc.getVerificationStatus() == KycVerificationStatus.VERIFIED || isRequiredType)) {
            throw new BadRequestException(
                    "Verified or required KYC documents cannot be removed after store approval. Upload a replacement if details change."
            );
        }

        String publicId = doc.getStoragePublicId();
        String resourceType = doc.getStorageResourceType();
        KycDocumentType type = doc.getDocumentType();
        kycDocumentRepository.delete(doc);
        kycDocumentRepository.flush();
        return new DeleteKycOutcome(publicId, resourceType, seller.getId(), type);
    }
}
