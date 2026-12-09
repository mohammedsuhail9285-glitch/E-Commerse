package com.ecommerce.service;

import com.ecommerce.dto.SellerKycDocumentResponse;
import com.ecommerce.entity.KycDocumentType;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerKycDocument;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.mapper.SellerMapper;
import com.ecommerce.service.KycDocumentStorageGateway.StoredPrivateDocument;
import com.ecommerce.service.KycDocumentValidator.ValidatedKycDocument;
import com.ecommerce.service.SellerKycPersistenceService.DeleteKycOutcome;
import com.ecommerce.service.SellerKycPersistenceService.SaveKycOutcome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Coordinates seller KYC upload validation, private cloud storage, authorized retrieval,
 * and safe cloud cleanup without leaking private storage identifiers or URLs.
 */
@Service
public class SellerKycService {

    private static final Logger log = LoggerFactory.getLogger(SellerKycService.class);

    private final SellerKycPersistenceService persistenceService;
    private final KycDocumentValidator validator;
    private final KycDocumentStorageGateway storageGateway;

    public SellerKycService(
            SellerKycPersistenceService persistenceService,
            KycDocumentValidator validator,
            KycDocumentStorageGateway storageGateway
    ) {
        this.persistenceService = persistenceService;
        this.validator = validator;
        this.storageGateway = storageGateway;
    }

    public record KycDocumentDownload(byte[] content, String contentType, String originalFilename) {
    }

    public SellerKycDocumentResponse uploadSellerDocument(
            Long userId,
            KycDocumentType documentType,
            String documentReference,
            MultipartFile file
    ) {
        if (documentType == null) {
            throw new BadRequestException("KYC document type is required.");
        }

        Seller seller = persistenceService.loadSellerForKycUpload(userId);
        ValidatedKycDocument validated = validator.validate(file);
        String maskedRef = SellerMapper.maskDocumentReference(documentReference);

        StoredPrivateDocument stored = storageGateway.uploadPrivateDocument(
                validated.content(),
                validated.originalFilename(),
                validated.contentType(),
                seller.getId()
        );

        SaveKycOutcome outcome;
        try {
            outcome = persistenceService.saveUploadedDocument(
                    userId,
                    documentType,
                    maskedRef,
                    validated.contentType(),
                    validated.originalFilename(),
                    stored
            );
        } catch (RuntimeException ex) {
            safeDeleteCloudAsset(stored.storagePublicId(), stored.storageResourceType(), seller.getId());
            throw ex;
        }

        if (outcome.replacedPublicId() != null
                && !outcome.replacedPublicId().equals(stored.storagePublicId())) {
            safeDeleteCloudAsset(outcome.replacedPublicId(), outcome.replacedResourceType(), seller.getId());
        }

        log.info("Uploaded private KYC document type={} for seller id={}.", documentType, seller.getId());
        return SellerMapper.toKycResponse(outcome.saved());
    }

    public KycDocumentDownload downloadOwnedDocument(Long userId, Long docId) {
        SellerKycDocument doc = persistenceService.loadDocumentOwnedBySeller(userId, docId);
        return fetchDocumentBytes(doc);
    }

    public KycDocumentDownload downloadDocumentForAdmin(Long sellerId, Long docId) {
        SellerKycDocument doc = persistenceService.loadDocumentForAdmin(sellerId, docId);
        return fetchDocumentBytes(doc);
    }

    public void deleteOwnedDocument(Long userId, Long docId) {
        DeleteKycOutcome outcome = persistenceService.deleteDocumentOwnedBySeller(userId, docId);
        safeDeleteCloudAsset(outcome.deletedPublicId(), outcome.deletedResourceType(), outcome.sellerId());
        log.info("Deleted KYC document id={} type={} for seller id={}.",
                docId, outcome.documentType(), outcome.sellerId());
    }

    private KycDocumentDownload fetchDocumentBytes(SellerKycDocument doc) {
        byte[] content = storageGateway.downloadPrivateDocument(
                doc.getStoragePublicId(),
                doc.getStorageResourceType(),
                doc.getContentType()
        );
        return new KycDocumentDownload(content, doc.getContentType(), doc.getOriginalFilename());
    }

    private void safeDeleteCloudAsset(String publicId, String resourceType, Long sellerId) {
        if (publicId == null || publicId.isBlank()) {
            return;
        }
        try {
            storageGateway.deletePrivateDocument(publicId, resourceType);
        } catch (RuntimeException ex) {
            log.warn("Failed to clean up private KYC asset for seller id={}: {}", sellerId, ex.getMessage());
        }
    }
}
