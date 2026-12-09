package com.ecommerce.controller;

import com.ecommerce.dto.SellerAuthResponse;
import com.ecommerce.dto.SellerKycDocumentResponse;
import com.ecommerce.dto.SellerProfileResponse;
import com.ecommerce.dto.SellerProfileUpdateRequest;
import com.ecommerce.dto.SellerRegisterRequest;
import com.ecommerce.entity.KycDocumentType;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.SellerAccountService;
import com.ecommerce.service.SellerAccountService.SellerAuthResult;
import com.ecommerce.service.SellerKycService;
import com.ecommerce.service.SellerKycService.KycDocumentDownload;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * REST endpoints for seller self-registration, authenticated storefront profile management,
 * and private KYC document uploads/access strictly scoped to the authenticated seller.
 */
@RestController
@RequestMapping("/api/seller")
public class SellerController {

    private final SellerAccountService sellerAccountService;
    private final SellerKycService sellerKycService;
    private final JwtService jwtService;

    public SellerController(
            SellerAccountService sellerAccountService,
            SellerKycService sellerKycService,
            JwtService jwtService
    ) {
        this.sellerAccountService = sellerAccountService;
        this.sellerKycService = sellerKycService;
        this.jwtService = jwtService;
    }

    @PostMapping("/register")
    public ResponseEntity<SellerAuthResponse> registerSeller(@Valid @RequestBody SellerRegisterRequest request) {
        SellerAuthResult result = sellerAccountService.registerSeller(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, jwtService.buildAuthCookie(result.token()).toString())
                .body(result.response());
    }

    @PreAuthorize("hasRole('SELLER')")
    @GetMapping("/me")
    public ResponseEntity<SellerProfileResponse> getMyProfile(
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(sellerAccountService.getAuthenticatedSellerProfile(requireSellerUserId(principal)));
    }

    @PreAuthorize("hasRole('SELLER')")
    @PutMapping("/profile")
    public ResponseEntity<SellerProfileResponse> updateMyProfile(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @Valid @RequestBody SellerProfileUpdateRequest request
    ) {
        return ResponseEntity.ok(
                sellerAccountService.updateAuthenticatedSellerProfile(requireSellerUserId(principal), request)
        );
    }

    @PreAuthorize("hasRole('SELLER')")
    @PostMapping(value = "/kyc", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SellerKycDocumentResponse> uploadKycDocument(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @RequestParam("documentType") KycDocumentType documentType,
            @RequestParam(value = "documentReference", required = false) String documentReference,
            @RequestPart("file") MultipartFile file
    ) {
        SellerKycDocumentResponse uploaded = sellerKycService.uploadSellerDocument(
                requireSellerUserId(principal),
                documentType,
                documentReference,
                file
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(uploaded);
    }

    @PreAuthorize("hasRole('SELLER')")
    @GetMapping("/kyc/{docId}/view")
    public ResponseEntity<byte[]> viewOwnedKycDocument(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @PathVariable Long docId
    ) {
        KycDocumentDownload download = sellerKycService.downloadOwnedDocument(
                requireSellerUserId(principal),
                docId
        );
        return buildPrivateDocumentResponse(download);
    }

    @PreAuthorize("hasRole('SELLER')")
    @DeleteMapping("/kyc/{docId}")
    public ResponseEntity<Map<String, Object>> deleteOwnedKycDocument(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @PathVariable Long docId
    ) {
        sellerKycService.deleteOwnedDocument(requireSellerUserId(principal), docId);
        return ResponseEntity.ok(Map.of(
                "deleted", true,
                "documentId", docId,
                "message", "KYC document deleted successfully."
        ));
    }

    static ResponseEntity<byte[]> buildPrivateDocumentResponse(KycDocumentDownload download) {
        ContentDisposition disposition = ContentDisposition.inline()
                .filename(download.originalFilename(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(download.content());
    }

    private static Long requireSellerUserId(ShopSphereUserDetails principal) {
        if (principal == null || principal.getUserId() == null) {
            throw new InsufficientAuthenticationException("Seller authentication is required.");
        }
        return principal.getUserId();
    }
}
