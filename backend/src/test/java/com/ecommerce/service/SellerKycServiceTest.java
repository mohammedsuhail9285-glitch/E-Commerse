package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.dto.SellerKycDocumentResponse;
import com.ecommerce.entity.KycDocumentType;
import com.ecommerce.entity.KycVerificationStatus;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.entity.SellerKycDocument;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.repository.SellerKycDocumentRepository;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.service.KycDocumentStorageGateway.StoredPrivateDocument;
import com.ecommerce.service.SellerKycPersistenceService.SaveKycOutcome;
import com.ecommerce.service.SellerKycService.KycDocumentDownload;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class SellerKycServiceTest {

    @Test
    void uploadReplacesOldCloudAssetCleansUpOrphanOnDbFailureAndResponseHidesCloudIds() {
        SellerKycPersistenceService persistenceService = mock(SellerKycPersistenceService.class);
        KycDocumentValidator validator = new KycDocumentValidator(5L * 1024L * 1024L);
        KycDocumentStorageGateway storageGateway = mock(KycDocumentStorageGateway.class);

        SellerKycService service = new SellerKycService(persistenceService, validator, storageGateway);

        Seller seller = new Seller();
        seller.setId(31L);
        seller.setApprovalStatus(SellerApprovalStatus.PENDING_APPROVAL);

        byte[] pdfBytes = "%PDF-1.7\nKYC Document".getBytes(StandardCharsets.US_ASCII);
        MockMultipartFile file = new MockMultipartFile("file", "pan_card.pdf", "application/pdf", pdfBytes);

        when(persistenceService.loadSellerForKycUpload(200L)).thenReturn(seller);
        when(storageGateway.uploadPrivateDocument(any(byte[].class), eq("pan_card.pdf"), eq("application/pdf"), eq(31L)))
                .thenReturn(new StoredPrivateDocument("shopsphere/seller-kyc/seller-31/new_key", "raw", (long) pdfBytes.length));

        SellerKycDocument savedDoc = new SellerKycDocument();
        savedDoc.setId(9L);
        savedDoc.setSeller(seller);
        savedDoc.setDocumentType(KycDocumentType.PAN_CARD);
        savedDoc.setDocumentReference("XXXXXX234F");
        savedDoc.setStoragePublicId("shopsphere/seller-kyc/seller-31/new_key");
        savedDoc.setStorageResourceType("raw");
        savedDoc.setContentType("application/pdf");
        savedDoc.setOriginalFilename("pan_card.pdf");
        savedDoc.setByteSize((long) pdfBytes.length);
        savedDoc.setVerificationStatus(KycVerificationStatus.PENDING);

        when(persistenceService.saveUploadedDocument(
                eq(200L),
                eq(KycDocumentType.PAN_CARD),
                eq("XXXXXX234F"),
                eq("application/pdf"),
                eq("pan_card.pdf"),
                any(StoredPrivateDocument.class)
        )).thenReturn(new SaveKycOutcome(savedDoc, "shopsphere/seller-kyc/seller-31/old_key", "raw"));

        SellerKycDocumentResponse response = service.uploadSellerDocument(200L, KycDocumentType.PAN_CARD, "ABCDE1234F", file);
        assertThat(response.id()).isEqualTo(9L);
        assertThat(response.documentType()).isEqualTo(KycDocumentType.PAN_CARD);
        assertThat(response.documentReference()).isEqualTo("XXXXXX234F");
        assertThat(response.verificationStatus()).isEqualTo(KycVerificationStatus.PENDING);
        verify(storageGateway).deletePrivateDocument("shopsphere/seller-kyc/seller-31/old_key", "raw");

        // Database persistence failure cleans up newly uploaded private cloud asset
        when(storageGateway.uploadPrivateDocument(any(byte[].class), eq("pan_card.pdf"), eq("application/pdf"), eq(31L)))
                .thenReturn(new StoredPrivateDocument("shopsphere/seller-kyc/seller-31/orphan_key", "raw", (long) pdfBytes.length));
        when(persistenceService.saveUploadedDocument(any(), any(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("DB save failure"));

        assertThatThrownBy(() -> service.uploadSellerDocument(200L, KycDocumentType.PAN_CARD, "ABCDE1234F", file))
                .isInstanceOf(IllegalStateException.class);
        verify(storageGateway).deletePrivateDocument("shopsphere/seller-kyc/seller-31/orphan_key", "raw");
    }

    @Test
    void persistenceEnforcesSellerOwnershipIdorProtectionOnViewAndDelete() {
        SellerRepository sellerRepository = mock(SellerRepository.class);
        SellerKycDocumentRepository kycDocumentRepository = mock(SellerKycDocumentRepository.class);
        SellerKycPersistenceService persistence = new SellerKycPersistenceService(sellerRepository, kycDocumentRepository);

        Seller ownerSeller = new Seller();
        ownerSeller.setId(10L);
        ownerSeller.setApprovalStatus(SellerApprovalStatus.PENDING_APPROVAL);

        Seller otherSeller = new Seller();
        otherSeller.setId(20L);
        otherSeller.setApprovalStatus(SellerApprovalStatus.PENDING_APPROVAL);

        SellerKycDocument ownerDoc = new SellerKycDocument();
        ownerDoc.setId(77L);
        ownerDoc.setSeller(ownerSeller);
        ownerDoc.setDocumentType(KycDocumentType.BANK_PROOF);
        ownerDoc.setStoragePublicId("shopsphere/seller-kyc/seller-10/cheque");
        ownerDoc.setStorageResourceType("image");
        ownerDoc.setContentType("image/png");
        ownerDoc.setOriginalFilename("cheque.png");
        ownerDoc.setByteSize(512L);

        when(sellerRepository.findByUserId(999L)).thenReturn(Optional.of(otherSeller));
        when(sellerRepository.findWithUserByUserId(999L)).thenReturn(Optional.of(otherSeller));
        when(kycDocumentRepository.findById(77L)).thenReturn(Optional.of(ownerDoc));

        // Seller B (userId=999) cannot view or delete Seller A's document (docId=77)
        assertThatThrownBy(() -> persistence.loadDocumentOwnedBySeller(999L, 77L))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("permission");

        assertThatThrownBy(() -> persistence.deleteDocumentOwnedBySeller(999L, 77L))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("permission");

        // Owner Seller A can view cleanly and Admin can view any seller's document by matching (sellerId, docId)
        when(sellerRepository.findByUserId(111L)).thenReturn(Optional.of(ownerSeller));
        when(kycDocumentRepository.findByIdAndSellerId(77L, 10L)).thenReturn(Optional.of(ownerDoc));

        KycDocumentStorageGateway gateway = mock(KycDocumentStorageGateway.class);
        when(gateway.downloadPrivateDocument("shopsphere/seller-kyc/seller-10/cheque", "image", "image/png"))
                .thenReturn(new byte[]{1, 2, 3, 4});
        SellerKycService kycService = new SellerKycService(persistence, new KycDocumentValidator(5_242_880L), gateway);

        KycDocumentDownload ownerDownload = kycService.downloadOwnedDocument(111L, 77L);
        assertThat(ownerDownload.content()).containsExactly(1, 2, 3, 4);

        KycDocumentDownload adminDownload = kycService.downloadDocumentForAdmin(10L, 77L);
        assertThat(adminDownload.originalFilename()).isEqualTo("cheque.png");
    }

    @Test
    void replacingVerifiedOrRequiredKycOnApprovedSellerResetsApprovalAndDeactivatesStore() {
        SellerRepository sellerRepository = mock(SellerRepository.class);
        SellerKycDocumentRepository kycDocumentRepository = mock(SellerKycDocumentRepository.class);
        SellerKycPersistenceService persistence = new SellerKycPersistenceService(sellerRepository, kycDocumentRepository);

        Seller approvedSeller = new Seller();
        approvedSeller.setId(55L);
        approvedSeller.setApprovalStatus(SellerApprovalStatus.APPROVED);
        approvedSeller.setActive(true);
        approvedSeller.setGstin(null);

        SellerKycDocument verifiedPan = new SellerKycDocument();
        verifiedPan.setId(88L);
        verifiedPan.setSeller(approvedSeller);
        verifiedPan.setDocumentType(KycDocumentType.PAN_CARD);
        verifiedPan.setStoragePublicId("shopsphere/seller-kyc/seller-55/old-pan.pdf");
        verifiedPan.setStorageResourceType("raw");
        verifiedPan.setVerificationStatus(KycVerificationStatus.VERIFIED);

        when(sellerRepository.findWithUserByUserId(500L)).thenReturn(Optional.of(approvedSeller));
        when(kycDocumentRepository.findBySellerIdAndDocumentType(55L, KycDocumentType.PAN_CARD))
                .thenReturn(Optional.of(verifiedPan));
        when(sellerRepository.save(any(Seller.class))).thenAnswer(inv -> inv.getArgument(0));
        when(kycDocumentRepository.saveAndFlush(any(SellerKycDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        // Approved seller cannot delete required KYC document
        when(kycDocumentRepository.findById(88L)).thenReturn(Optional.of(verifiedPan));
        assertThatThrownBy(() -> persistence.deleteDocumentOwnedBySeller(500L, 88L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("cannot be removed after store approval");

        // Replacing verified/required KYC on approved store resets doc to PENDING and store to PENDING_APPROVAL + inactive
        SaveKycOutcome outcome = persistence.saveUploadedDocument(
                500L,
                KycDocumentType.PAN_CARD,
                "XXXXXX56G",
                "application/pdf",
                "new_pan.pdf",
                new StoredPrivateDocument("shopsphere/seller-kyc/seller-55/kyc-new.pdf", "raw", 4096L)
        );
        assertThat(outcome.replacedPublicId()).isEqualTo("shopsphere/seller-kyc/seller-55/old-pan.pdf");
        assertThat(outcome.saved().getVerificationStatus()).isEqualTo(KycVerificationStatus.PENDING);
        assertThat(approvedSeller.getApprovalStatus()).isEqualTo(SellerApprovalStatus.PENDING_APPROVAL);
        assertThat(approvedSeller.getActive()).isFalse();
        assertThat(approvedSeller.isOperational()).isFalse();
    }
}
