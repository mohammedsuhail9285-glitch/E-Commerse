package com.ecommerce.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.ProductImageResponse;
import com.ecommerce.dto.ProductPermanentDeleteResponse;
import com.ecommerce.dto.SellerProductDashboardStatsResponse;
import com.ecommerce.dto.SellerProductResponse;
import com.ecommerce.entity.ProductApprovalStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.entity.User;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.exception.ResourceInUseException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.security.JwtAuthenticationFilter;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.RestAccessDeniedHandler;
import com.ecommerce.security.RestAuthenticationEntryPoint;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.security.ShopSphereUserDetailsService;
import com.ecommerce.security.TokenRevocationService;
import com.ecommerce.service.ProductImageService;
import com.ecommerce.service.SellerAccountService;
import com.ecommerce.service.SellerProductService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SellerProductController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class SellerProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SellerProductService sellerProductService;

    @MockitoBean
    private SellerAccountService sellerAccountService;

    @MockitoBean
    private ProductImageService productImageService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @Test
    void unauthenticatedAndCustomerAreBlockedFromSellerProductEndpoints() throws Exception {
        ShopSphereUserDetails customer = principalFor(5L, "customer@shopsphere.test", Role.CUSTOMER);

        mockMvc.perform(get("/api/seller/products")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/seller/dashboard/stats")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/seller/products")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/seller/products").with(user(customer))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/seller/dashboard/stats").with(user(customer))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/seller/products")
                        .with(user(customer))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void csrfTokenIsRequiredForSellerProductAndImageMutations() throws Exception {
        ShopSphereUserDetails seller = principalFor(100L, "seller@shopsphere.test", Role.SELLER);

        mockMvc.perform(post("/api/seller/products")
                        .with(user(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Cold Pressed Gingelly Oil",
                                  "description": "1L wood pressed oil",
                                  "price": 450.00,
                                  "category": "Grocery",
                                  "brand": "Kovai",
                                  "sku": "OIL-100",
                                  "stockQuantity": 12
                                }
                                """))
                .andExpect(status().isForbidden());

        MockMultipartFile file = new MockMultipartFile("files", "oil.jpg", "image/jpeg", new byte[]{1, 2, 3});
        mockMvc.perform(multipart("/api/seller/products/10/images")
                        .file(file)
                        .with(user(seller)))
                .andExpect(status().isForbidden());
    }

    @Test
    void sellerCanListStatsProductsCreateUpdateInventoryToggleAndDeleteWithOwnershipAndValidation() throws Exception {
        ShopSphereUserDetails seller = principalFor(100L, "seller@shopsphere.test", Role.SELLER);
        Seller operational = sellerEntity(10L, 100L);
        SellerProductResponse item = sampleProduct(71L, ProductApprovalStatus.PENDING_REVIEW, true);

        when(sellerProductService.getSellerDashboardStats(100L))
                .thenReturn(new SellerProductDashboardStatsResponse(5, 3, 1, 1, 1, 1, 2));

        mockMvc.perform(get("/api/seller/dashboard/stats").with(user(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProducts").value(5))
                .andExpect(jsonPath("$.liveProducts").value(3))
                .andExpect(jsonPath("$.pendingReviewProducts").value(1));

        when(sellerProductService.getSellerProducts(
                eq(100L), any(), any(), any(), any(), any(), any(), any(), anyInt(), anyInt()
        )).thenReturn(new PagedResponse<>(List.of(item), 0, 15, 1L, 1, true, true));

        mockMvc.perform(get("/api/seller/products").with(user(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(71))
                .andExpect(jsonPath("$.content[0].approvalStatus").value("PENDING_REVIEW"));

        when(sellerProductService.createSellerProduct(eq(100L), any())).thenReturn(item);

        mockMvc.perform(post("/api/seller/products")
                        .with(user(seller))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Pollachi Coconut Oil",
                                  "description": "Cold pressed pure coconut oil",
                                  "price": 399.00,
                                  "category": "Grocery",
                                  "brand": "Kovai Naturals",
                                  "sku": "KOV-OIL-71",
                                  "stockQuantity": 20
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(71))
                .andExpect(jsonPath("$.approvalStatus").value("PENDING_REVIEW"));

        // Invalid price rejected cleanly with 400
        mockMvc.perform(post("/api/seller/products")
                        .with(user(seller))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Invalid Price Item",
                                  "description": "Should fail",
                                  "price": 0,
                                  "category": "Grocery",
                                  "brand": "Kovai",
                                  "sku": "BAD-01",
                                  "stockQuantity": -2
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.price").exists())
                .andExpect(jsonPath("$.validationErrors.stockQuantity").exists());

        // Duplicate SKU -> 409 Conflict
        when(sellerProductService.createSellerProduct(eq(100L), any()))
                .thenThrow(new DuplicateResourceException("A product with SKU 'DUP-01' already exists."));

        mockMvc.perform(post("/api/seller/products")
                        .with(user(seller))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Dup Item",
                                  "description": "Duplicate SKU",
                                  "price": 199.00,
                                  "category": "Grocery",
                                  "brand": "Kovai",
                                  "sku": "DUP-01",
                                  "stockQuantity": 5
                                }
                                """))
                .andExpect(status().isConflict());

        // Inventory quick update + status toggle preserve moderation
        SellerProductResponse approved = sampleProduct(71L, ProductApprovalStatus.APPROVED, false);
        when(sellerProductService.updateSellerProductInventory(eq(100L), eq(71L), any())).thenReturn(approved);
        mockMvc.perform(patch("/api/seller/products/71/inventory")
                        .with(user(seller))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "price": 420.00,
                                  "stockQuantity": 15
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("APPROVED"));

        when(sellerProductService.updateSellerProductStatus(100L, 71L, false)).thenReturn(approved);
        mockMvc.perform(patch("/api/seller/products/71/status")
                        .with(user(seller))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        // Image upload checks operational seller first & calls seller-scoped image service
        MockMultipartFile img = new MockMultipartFile("files", "front.jpg", "image/jpeg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
        when(sellerAccountService.requireOperationalSeller(100L)).thenReturn(operational);
        when(productImageService.uploadImagesForSeller(eq(71L), eq(10L), any(), any())).thenReturn(item);

        mockMvc.perform(multipart("/api/seller/products/71/images")
                        .file(img)
                        .with(user(seller))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(71));

        // Non-operational seller blocked from uploading images before touching ProductImageService
        ShopSphereUserDetails pendingSeller = principalFor(200L, "pending@shopsphere.test", Role.SELLER);
        when(sellerAccountService.requireOperationalSeller(200L))
                .thenThrow(new ForbiddenOperationException("Seller account is pending admin approval."));

        mockMvc.perform(multipart("/api/seller/products/71/images")
                        .file(img)
                        .with(user(pendingSeller))
                        .with(csrf()))
                .andExpect(status().isForbidden());
        verify(productImageService, never()).uploadImagesForSeller(eq(71L), eq(99L), any(), any());

        // Cross-seller IDOR -> 404
        when(sellerProductService.getSellerProductById(100L, 999L))
                .thenThrow(new ResourceNotFoundException("Product not found with id: 999"));
        mockMvc.perform(get("/api/seller/products/999").with(user(seller)))
                .andExpect(status().isNotFound());

        // Order-referenced permanent delete -> 409, unreferenced -> 200
        when(sellerProductService.permanentlyDeleteSellerProduct(100L, 71L))
                .thenThrow(new ResourceInUseException("Cannot permanently delete because referenced by orders."));
        mockMvc.perform(delete("/api/seller/products/71/permanent")
                        .with(user(seller))
                        .with(csrf()))
                .andExpect(status().isConflict());

        when(sellerProductService.permanentlyDeleteSellerProduct(100L, 72L))
                .thenReturn(new ProductPermanentDeleteResponse(true, 72L, "Tea", "TEA-72", "Deleted."));
        mockMvc.perform(delete("/api/seller/products/72/permanent")
                        .with(user(seller))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(true));

        verify(productImageService).uploadImagesForSeller(eq(71L), eq(10L), any(), any());
    }

    @Test
    void sellerCanUpdateProductAndManageAllGalleryActions() throws Exception {
        ShopSphereUserDetails seller = principalFor(100L, "seller@shopsphere.test", Role.SELLER);
        Seller operational = sellerEntity(10L, 100L);
        SellerProductResponse updated = sampleProduct(71L, ProductApprovalStatus.PENDING_REVIEW, true);

        when(sellerAccountService.requireOperationalSeller(100L)).thenReturn(operational);
        when(sellerProductService.updateSellerProduct(eq(100L), eq(71L), any())).thenReturn(updated);
        when(productImageService.setPrimaryImageForSeller(71L, 10L, 5L)).thenReturn(updated);
        when(productImageService.reorderImagesForSeller(71L, 10L, List.of(5L, 4L))).thenReturn(updated);
        when(productImageService.deleteImageForSeller(71L, 10L, 4L)).thenReturn(updated);

        mockMvc.perform(put("/api/seller/products/71")
                        .with(user(seller))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Pollachi Coconut Oil Updated",
                                  "description": "Updated description",
                                  "price": 410.00,
                                  "category": "Grocery",
                                  "brand": "Kovai Naturals",
                                  "sku": "KOV-OIL-71",
                                  "stockQuantity": 18,
                                  "active": true
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/seller/products/71/images/5/primary")
                        .with(user(seller))
                        .with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/seller/products/71/images/order")
                        .with(user(seller))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageIds\":[5,4]}"))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/seller/products/71/images/4")
                        .with(user(seller))
                        .with(csrf()))
                .andExpect(status().isOk());
    }

    private static ShopSphereUserDetails principalFor(Long id, String email, Role role) {
        User u = new User();
        u.setId(id);
        u.setFullName("Test User " + id);
        u.setEmail(email);
        u.setPasswordHash("hashed");
        u.setRole(role);
        u.setActive(true);
        u.setTokenVersion(0L);
        return new ShopSphereUserDetails(u);
    }

    private static Seller sellerEntity(Long sellerId, Long userId) {
        User u = new User();
        u.setId(userId);
        u.setActive(true);
        Seller s = new Seller();
        s.setId(sellerId);
        s.setUser(u);
        s.setShopName("Kovai Naturals");
        s.setSlug("kovai-naturals");
        s.setApprovalStatus(SellerApprovalStatus.APPROVED);
        s.setActive(true);
        return s;
    }

    private static SellerProductResponse sampleProduct(
            Long id,
            ProductApprovalStatus approvalStatus,
            boolean active
    ) {
        return new SellerProductResponse(
                id,
                "Pollachi Coconut Oil",
                "Cold pressed pure coconut oil",
                new BigDecimal("399.00"),
                "Grocery",
                "Kovai Naturals",
                "KOV-OIL-" + id,
                "https://res.cloudinary.com/demo/image/upload/v1/oil.jpg",
                20,
                active,
                approvalStatus,
                null,
                Instant.now(),
                null,
                10L,
                "Kovai Naturals",
                "kovai-naturals",
                false,
                SellerApprovalStatus.APPROVED,
                true,
                Instant.now(),
                Instant.now(),
                List.of(new ProductImageResponse(5L, "https://res.cloudinary.com/demo/image/upload/v1/oil.jpg", "Oil", 0, true))
        );
    }
}
