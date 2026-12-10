package com.ecommerce.controller;

import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.ProductModerationPayloads.ProductStatusUpdateRequest;
import com.ecommerce.dto.ProductModerationPayloads.SellerInventoryUpdateRequest;
import com.ecommerce.dto.ProductPermanentDeleteResponse;
import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.ReorderProductImagesRequest;
import com.ecommerce.dto.SellerProductDashboardStatsResponse;
import com.ecommerce.dto.SellerProductResponse;
import com.ecommerce.entity.ProductApprovalStatus;
import com.ecommerce.entity.Seller;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.ProductImageService;
import com.ecommerce.service.SellerAccountService;
import com.ecommerce.service.SellerProductService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
 * Seller-only REST APIs for managing products and gallery images strictly scoped to
 * the authenticated seller's storefront. Client-supplied seller IDs are never accepted.
 */
@RestController
@RequestMapping("/api/seller")
@PreAuthorize("hasRole('SELLER')")
public class SellerProductController {

    private final SellerProductService sellerProductService;
    private final SellerAccountService sellerAccountService;
    private final ProductImageService productImageService;

    public SellerProductController(
            SellerProductService sellerProductService,
            SellerAccountService sellerAccountService,
            ProductImageService productImageService
    ) {
        this.sellerProductService = sellerProductService;
        this.sellerAccountService = sellerAccountService;
        this.productImageService = productImageService;
    }

    @GetMapping("/dashboard/stats")
    public ResponseEntity<SellerProductDashboardStatsResponse> getDashboardStats(
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(sellerProductService.getSellerDashboardStats(requireUserId(principal)));
    }

    @GetMapping("/products/categories")
    public ResponseEntity<List<String>> getSellerCategories(
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(sellerProductService.getSellerCategories(requireUserId(principal)));
    }

    @GetMapping("/products")
    public ResponseEntity<PagedResponse<SellerProductResponse>> listSellerProducts(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) ProductApprovalStatus approvalStatus,
            @RequestParam(required = false) String stockStatus,
            @RequestParam(defaultValue = "updatedAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(sellerProductService.getSellerProducts(
                        requireUserId(principal),
                        search,
                        category,
                        active,
                        approvalStatus,
                        stockStatus,
                        sortBy,
                        sortDir,
                        page,
                        size
                ));
    }

    @GetMapping("/products/{id}")
    public ResponseEntity<SellerProductResponse> getSellerProduct(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @PathVariable Long id
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(sellerProductService.getSellerProductById(requireUserId(principal), id));
    }

    @PostMapping("/products")
    public ResponseEntity<SellerProductResponse> createSellerProduct(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @Valid @RequestBody ProductRequest request
    ) {
        SellerProductResponse created = sellerProductService.createSellerProduct(requireUserId(principal), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/products/{id}")
    public ResponseEntity<SellerProductResponse> updateSellerProduct(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @PathVariable Long id,
            @Valid @RequestBody ProductRequest request
    ) {
        return ResponseEntity.ok(
                sellerProductService.updateSellerProduct(requireUserId(principal), id, request)
        );
    }

    @PatchMapping("/products/{id}/inventory")
    public ResponseEntity<SellerProductResponse> updateSellerProductInventory(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @PathVariable Long id,
            @Valid @RequestBody SellerInventoryUpdateRequest request
    ) {
        return ResponseEntity.ok(
                sellerProductService.updateSellerProductInventory(requireUserId(principal), id, request)
        );
    }

    @PatchMapping("/products/{id}/status")
    public ResponseEntity<SellerProductResponse> updateSellerProductStatus(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @PathVariable Long id,
            @Valid @RequestBody ProductStatusUpdateRequest request
    ) {
        return ResponseEntity.ok(
                sellerProductService.updateSellerProductStatus(
                        requireUserId(principal),
                        id,
                        Boolean.TRUE.equals(request.active())
                )
        );
    }

    @DeleteMapping("/products/{id}/permanent")
    public ResponseEntity<ProductPermanentDeleteResponse> permanentlyDeleteSellerProduct(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(
                sellerProductService.permanentlyDeleteSellerProduct(requireUserId(principal), id)
        );
    }

    @PostMapping(value = "/products/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SellerProductResponse> uploadSellerProductImages(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @PathVariable Long id,
            @RequestPart("files") List<MultipartFile> files,
            @RequestParam(required = false) Integer primaryIndex
    ) {
        Seller operational = sellerAccountService.requireOperationalSeller(requireUserId(principal));
        SellerProductResponse updated = productImageService.uploadImagesForSeller(
                id,
                operational.getId(),
                files,
                primaryIndex
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(updated);
    }

    @PutMapping(value = "/products/{id}/images/{imageId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SellerProductResponse> replaceSellerProductImage(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @PathVariable Long id,
            @PathVariable Long imageId,
            @RequestPart("file") MultipartFile file
    ) {
        Seller operational = sellerAccountService.requireOperationalSeller(requireUserId(principal));
        return ResponseEntity.ok(
                productImageService.replaceImageForSeller(id, operational.getId(), imageId, file)
        );
    }

    @PatchMapping("/products/{id}/images/{imageId}/primary")
    public ResponseEntity<SellerProductResponse> setPrimarySellerProductImage(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @PathVariable Long id,
            @PathVariable Long imageId
    ) {
        Seller operational = sellerAccountService.requireOperationalSeller(requireUserId(principal));
        return ResponseEntity.ok(
                productImageService.setPrimaryImageForSeller(id, operational.getId(), imageId)
        );
    }

    @PutMapping("/products/{id}/images/order")
    public ResponseEntity<SellerProductResponse> reorderSellerProductImages(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @PathVariable Long id,
            @Valid @RequestBody ReorderProductImagesRequest request
    ) {
        Seller operational = sellerAccountService.requireOperationalSeller(requireUserId(principal));
        return ResponseEntity.ok(
                productImageService.reorderImagesForSeller(id, operational.getId(), request.imageIds())
        );
    }

    @DeleteMapping("/products/{id}/images/{imageId}")
    public ResponseEntity<SellerProductResponse> deleteSellerProductImage(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @PathVariable Long id,
            @PathVariable Long imageId
    ) {
        Seller operational = sellerAccountService.requireOperationalSeller(requireUserId(principal));
        return ResponseEntity.ok(
                productImageService.deleteImageForSeller(id, operational.getId(), imageId)
        );
    }

    private static Long requireUserId(ShopSphereUserDetails principal) {
        if (principal == null || principal.getUserId() == null) {
            throw new InsufficientAuthenticationException("Seller authentication is required.");
        }
        return principal.getUserId();
    }
}
