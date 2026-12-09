package com.ecommerce.controller;

import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.ProductPermanentDeleteResponse;
import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.dto.ReorderProductImagesRequest;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.service.ProductImageService;
import com.ecommerce.service.ProductService;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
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
 * REST API endpoints for product browsing, search, filtering, and admin product management.
 * Write endpoints and inactive product queries are protected with Spring Security ADMIN authorization.
 */
@RestController
@RequestMapping("/api/products")
public class ProductController {

    private static final CacheControl PUBLIC_PRODUCT_CACHE =
            CacheControl.maxAge(30, TimeUnit.SECONDS).staleWhileRevalidate(60, TimeUnit.SECONDS).cachePublic();
    private static final CacheControl NO_STORE_CACHE = CacheControl.noStore();

    private final ProductService productService;
    private final ProductImageService productImageService;

    public ProductController(ProductService productService, ProductImageService productImageService) {
        this.productService = productService;
        this.productImageService = productImageService;
    }

    @GetMapping
    public ResponseEntity<PagedResponse<ProductResponse>> getProducts(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "false") boolean includeInactive,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size,
            Authentication authentication
    ) {
        boolean adminScoped = includeInactive || Boolean.FALSE.equals(active);
        if (adminScoped) {
            requireAdminForInactive(authentication);
        }
        return ResponseEntity.ok()
                .cacheControl(adminScoped ? NO_STORE_CACHE : PUBLIC_PRODUCT_CACHE)
                .body(
                        productService.getProducts(
                                search, category, minPrice, maxPrice, active, includeInactive, sortBy, sortDir, page, size
                        )
                );
    }

    @GetMapping("/categories")
    public ResponseEntity<List<String>> getCategories(
            @RequestParam(defaultValue = "false") boolean includeInactive,
            Authentication authentication
    ) {
        if (includeInactive) {
            requireAdminForInactive(authentication);
        }
        return ResponseEntity.ok()
                .cacheControl(includeInactive ? NO_STORE_CACHE : PUBLIC_PRODUCT_CACHE)
                .body(productService.getCategories(includeInactive));
    }

    @GetMapping("/batch")
    public ResponseEntity<List<ProductResponse>> getProductsBatch(@RequestParam(defaultValue = "") List<Long> ids) {
        return ResponseEntity.ok()
                .cacheControl(NO_STORE_CACHE)
                .body(productService.getProductsByIds(ids));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProductResponse> getProductById(
            @PathVariable Long id,
            @RequestParam(defaultValue = "false") boolean includeInactive,
            Authentication authentication
    ) {
        if (includeInactive) {
            requireAdminForInactive(authentication);
        }
        return ResponseEntity.ok()
                .cacheControl(includeInactive ? NO_STORE_CACHE : PUBLIC_PRODUCT_CACHE)
                .body(productService.getProductById(id, includeInactive));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public ResponseEntity<ProductResponse> createProduct(@Valid @RequestBody ProductRequest request) {
        ProductResponse created = productService.createProduct(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public ResponseEntity<ProductResponse> updateProduct(
            @PathVariable Long id,
            @Valid @RequestBody ProductRequest request
    ) {
        return ResponseEntity.ok(productService.updateProduct(id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<ProductResponse> deactivateProduct(@PathVariable Long id) {
        return ResponseEntity.ok(productService.deactivateProduct(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}/permanent")
    public ResponseEntity<ProductPermanentDeleteResponse> permanentlyDeleteProduct(@PathVariable Long id) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Product ID must be a positive number.");
        }
        return ResponseEntity.ok(productService.permanentlyDeleteProduct(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(value = "/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ProductResponse> uploadProductImages(
            @PathVariable Long id,
            @RequestPart("files") List<MultipartFile> files,
            @RequestParam(required = false) Integer primaryIndex
    ) {
        ProductResponse updated = productImageService.uploadImages(id, files, primaryIndex);
        return ResponseEntity.status(HttpStatus.CREATED).body(updated);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping(value = "/{id}/images/{imageId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ProductResponse> replaceProductImage(
            @PathVariable Long id,
            @PathVariable Long imageId,
            @RequestPart("file") MultipartFile file
    ) {
        return ResponseEntity.ok(productImageService.replaceImage(id, imageId, file));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/{id}/images/{imageId}/primary")
    public ResponseEntity<ProductResponse> setPrimaryProductImage(
            @PathVariable Long id,
            @PathVariable Long imageId
    ) {
        return ResponseEntity.ok(productImageService.setPrimaryImage(id, imageId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}/images/order")
    public ResponseEntity<ProductResponse> reorderProductImages(
            @PathVariable Long id,
            @Valid @RequestBody ReorderProductImagesRequest request
    ) {
        return ResponseEntity.ok(productImageService.reorderImages(id, request.imageIds()));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}/images/{imageId}")
    public ResponseEntity<ProductResponse> deleteProductImage(
            @PathVariable Long id,
            @PathVariable Long imageId
    ) {
        return ResponseEntity.ok(productImageService.deleteImage(id, imageId));
    }

    private static void requireAdminForInactive(Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new InsufficientAuthenticationException("Authentication is required to view inactive products.");
        }
        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        if (!isAdmin) {
            throw new ForbiddenOperationException("Only administrators can view inactive products.");
        }
    }
}
