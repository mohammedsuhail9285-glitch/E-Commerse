package com.ecommerce.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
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
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ImageStorageException;
import com.ecommerce.exception.ResourceInUseException;
import com.ecommerce.exception.ResourceNotFoundException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import com.ecommerce.security.JwtAuthenticationFilter;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.RestAccessDeniedHandler;
import com.ecommerce.security.RestAuthenticationEntryPoint;
import com.ecommerce.security.ShopSphereUserDetailsService;
import com.ecommerce.security.TokenRevocationService;
import com.ecommerce.service.ProductImageService;
import com.ecommerce.service.ProductService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ProductController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TokenRevocationService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class ProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductService productService;

    @MockitoBean
    private ProductImageService productImageService;

    @MockitoBean
    private ShopSphereUserDetailsService userDetailsService;

    @Test
    void getProductsReturnsPagedProducts() throws Exception {
        ProductResponse product = sampleResponse(1L, "Sony Headphones", "AUD-01", true);
        PagedResponse<ProductResponse> page = new PagedResponse<>(
                List.of(product), 0, 12, 1L, 1, true, true
        );
        when(productService.getProducts(any(), any(), any(), any(), any(), anyBoolean(), any(), any(), anyInt(), anyInt()))
                .thenReturn(page);

        mockMvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Sony Headphones"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void getProductsForwardsCombinedSearchCategoryPriceSortAndPaginationParameters() throws Exception {
        ProductResponse product = sampleResponse(3L, "Wireless DAC", "AUD-03", true);
        PagedResponse<ProductResponse> page = new PagedResponse<>(
                List.of(product), 1, 8, 12L, 2, false, true
        );
        when(productService.getProducts(
                eq("wireless"),
                eq("Audio"),
                eq(new BigDecimal("1000")),
                eq(new BigDecimal("9000")),
                eq(null),
                eq(false),
                eq("price"),
                eq("asc"),
                eq(1),
                eq(8)
        )).thenReturn(page);

        mockMvc.perform(get("/api/products")
                        .param("search", "wireless")
                        .param("category", "Audio")
                        .param("minPrice", "1000")
                        .param("maxPrice", "9000")
                        .param("sortBy", "price")
                        .param("sortDir", "asc")
                        .param("page", "1")
                        .param("size", "8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].sku").value("AUD-03"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.totalElements").value(12));
    }

    @Test
    void getProductsReturns400ForInvalidPriceOrPaginationParameters() throws Exception {
        mockMvc.perform(get("/api/products").param("minPrice", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'minPrice'."));

        mockMvc.perform(get("/api/products").param("page", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'page'."));

        when(productService.getProducts(any(), any(), any(), any(), any(), anyBoolean(), any(), any(), anyInt(), anyInt()))
                .thenThrow(new BadRequestException("Minimum price cannot exceed maximum price."));

        mockMvc.perform(get("/api/products")
                        .param("minPrice", "5000")
                        .param("maxPrice", "1000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Minimum price cannot exceed maximum price."));
    }

    @Test
    void getCategoriesReturnsListOfCategories() throws Exception {
        when(productService.getCategories(false)).thenReturn(List.of("Audio", "Electronics"));

        mockMvc.perform(get("/api/products/categories"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string(HttpHeaders.CACHE_CONTROL, org.hamcrest.Matchers.containsString("max-age=30")))
                .andExpect(jsonPath("$[0]").value("Audio"))
                .andExpect(jsonPath("$[1]").value("Electronics"));
    }

    @Test
    void getProductsBatchReturnsOrderedActiveProductsWithoutStoreCaching() throws Exception {
        ProductResponse p1 = sampleResponse(2L, "Keyboard", "ELC-02", true);
        ProductResponse p2 = sampleResponse(1L, "Headphones", "AUD-01", true);
        when(productService.getProductsByIds(List.of(2L, 1L))).thenReturn(List.of(p1, p2));

        mockMvc.perform(get("/api/products/batch").param("ids", "2,1"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string(HttpHeaders.CACHE_CONTROL, org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(jsonPath("$[0].id").value(2))
                .andExpect(jsonPath("$[1].id").value(1));

        when(productService.getProductsByIds(List.of())).thenReturn(List.of());
        mockMvc.perform(get("/api/products/batch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void getProductByIdReturns404WhenNotFound() throws Exception {
        when(productService.getProductById(99L, false))
                .thenThrow(new ResourceNotFoundException("Product not found with id: 99"));

        mockMvc.perform(get("/api/products/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Product not found with id: 99"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void createProductReturns201WhenValid() throws Exception {
        ProductResponse created = sampleResponse(2L, "Mechanical Keyboard", "ELC-02", true);
        when(productService.createProduct(any())).thenReturn(created);

        String payload = """
                {
                  "name": "Mechanical Keyboard",
                  "description": "Wireless 75% keyboard",
                  "price": 8999.00,
                  "category": "Electronics",
                  "brand": "Keychron",
                  "sku": "ELC-02",
                  "imageUrl": "https://example.com/keyboard.jpg",
                  "stockQuantity": 12
                }
                """;

        mockMvc.perform(post("/api/products")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.sku").value("ELC-02"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void createProductReturns400OnValidationErrors() throws Exception {
        String invalidPayload = """
                {
                  "name": "",
                  "description": "Desc",
                  "price": -50,
                  "category": "Electronics",
                  "brand": "",
                  "sku": "",
                  "stockQuantity": -1
                }
                """;

        mockMvc.perform(post("/api/products")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.validationErrors.name").exists())
                .andExpect(jsonPath("$.validationErrors.price").exists())
                .andExpect(jsonPath("$.validationErrors.stockQuantity").exists());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void createProductReturns409OnDuplicateSku() throws Exception {
        when(productService.createProduct(any()))
                .thenThrow(new DuplicateResourceException("A product with SKU 'ELC-02' already exists."));

        String payload = """
                {
                  "name": "Mechanical Keyboard",
                  "description": "Wireless 75% keyboard",
                  "price": 8999.00,
                  "category": "Electronics",
                  "brand": "Keychron",
                  "sku": "ELC-02",
                  "stockQuantity": 12
                }
                """;

        mockMvc.perform(post("/api/products")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void updateProductReturns200WhenValid() throws Exception {
        ProductResponse updated = sampleResponse(2L, "Keyboard Pro", "ELC-02", true);
        when(productService.updateProduct(eq(2L), any())).thenReturn(updated);

        String payload = """
                {
                  "name": "Keyboard Pro",
                  "description": "Updated keyboard",
                  "price": 9499.00,
                  "category": "Electronics",
                  "brand": "Keychron",
                  "sku": "ELC-02",
                  "stockQuantity": 10,
                  "active": true
                }
                """;

        mockMvc.perform(put("/api/products/2")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Keyboard Pro"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void deleteProductDeactivatesAndReturnsInactiveProduct() throws Exception {
        ProductResponse deactivated = sampleResponse(2L, "Keyboard Pro", "ELC-02", false);
        when(productService.deactivateProduct(2L)).thenReturn(deactivated);

        mockMvc.perform(delete("/api/products/2").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void permanentlyDeleteProductHandlesSuccessMissingInvalidAndOrderConflict() throws Exception {
        when(productService.permanentlyDeleteProduct(2L)).thenReturn(
                new ProductPermanentDeleteResponse(
                        true,
                        2L,
                        "Keyboard Pro",
                        "ELC-02",
                        "Product \"Keyboard Pro\" (ELC-02) was permanently deleted."
                )
        );

        mockMvc.perform(delete("/api/products/2/permanent").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(true))
                .andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.sku").value("ELC-02"));

        when(productService.permanentlyDeleteProduct(99L))
                .thenThrow(new ResourceNotFoundException("Product not found with id: 99"));
        mockMvc.perform(delete("/api/products/99/permanent").with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Product not found with id: 99"));

        mockMvc.perform(delete("/api/products/0/permanent").with(csrf()))
                .andExpect(status().isBadRequest());

        when(productService.permanentlyDeleteProduct(5L))
                .thenThrow(new ResourceInUseException(
                        "Cannot permanently delete \"Keyboard Pro\" (ELC-02) because it is referenced by existing customer orders. Deactivate the product instead to hide it from the catalogue while preserving order history."
                ));
        mockMvc.perform(delete("/api/products/5/permanent").with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value(
                        "Cannot permanently delete \"Keyboard Pro\" (ELC-02) because it is referenced by existing customer orders. Deactivate the product instead to hide it from the catalogue while preserving order history."
                ));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotMutateProductsOrViewInactiveCatalog() throws Exception {
        String payload = """
                {
                  "name": "Blocked Product",
                  "description": "Unauthorized",
                  "price": 1999.00,
                  "category": "Electronics",
                  "brand": "BrandX",
                  "sku": "BLK-01",
                  "stockQuantity": 5
                }
                """;

        mockMvc.perform(post("/api/products")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/products/2")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/products/2").with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/products/2/permanent").with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/products").param("includeInactive", "true"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/products")
                        .param("search", "watch")
                        .param("minPrice", "100")
                        .param("active", "false"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticatedWriteOrInactiveProductQueryReturns401AndAdminAllowed() throws Exception {
        mockMvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/products/2/permanent"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/products").param("includeInactive", "true"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/products")
                        .param("search", "watch")
                        .param("active", "false"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanViewInactiveProducts() throws Exception {
        ProductResponse inactive = sampleResponse(9L, "Discontinued Watch", "WRB-09", false);
        when(productService.getProducts(any(), any(), any(), any(), any(), eq(true), any(), any(), anyInt(), anyInt()))
                .thenReturn(new PagedResponse<>(List.of(inactive), 0, 12, 1L, 1, true, true));

        mockMvc.perform(get("/api/products").param("includeInactive", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].active").value(false));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminImageEndpointsSupportUploadReplacePrimaryReorderDeleteAndErrorHandling() throws Exception {
        ProductImageResponse img1 = new ProductImageResponse(
                10L, "https://res.cloudinary.com/demo/1.jpg", "Product", 0, false
        );
        ProductImageResponse img2 = new ProductImageResponse(
                11L, "https://res.cloudinary.com/demo/2.webp", "Product", 1, true
        );
        ProductResponse galleryResponse = new ProductResponse(
                2L,
                "Headphones",
                "Wireless",
                new BigDecimal("8999.00"),
                "Audio",
                "Sony",
                "AUD-02",
                "https://res.cloudinary.com/demo/2.webp",
                12,
                true,
                Instant.now(),
                Instant.now(),
                List.of(img1, img2)
        );

        MockMultipartFile file1 = new MockMultipartFile("files", "1.jpg", "image/jpeg", new byte[]{1, 2, 3});
        MockMultipartFile file2 = new MockMultipartFile("files", "2.webp", "image/webp", new byte[]{4, 5, 6});
        when(productImageService.uploadImages(eq(2L), any(), eq(1))).thenReturn(galleryResponse);

        mockMvc.perform(multipart("/api/products/2/images")
                        .file(file1)
                        .file(file2)
                        .param("primaryIndex", "1")
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.imageUrl").value("https://res.cloudinary.com/demo/2.webp"))
                .andExpect(jsonPath("$.images.length()").value(2));

        MockMultipartFile replaceFile = new MockMultipartFile("file", "new.png", "image/png", new byte[]{7, 8, 9});
        when(productImageService.replaceImage(eq(2L), eq(10L), any())).thenReturn(galleryResponse);
        mockMvc.perform(multipart("/api/products/2/images/10")
                        .file(replaceFile)
                        .with(req -> {
                            req.setMethod("PUT");
                            return req;
                        })
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(2));

        when(productImageService.setPrimaryImage(2L, 11L)).thenReturn(galleryResponse);
        mockMvc.perform(patch("/api/products/2/images/11/primary").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value("https://res.cloudinary.com/demo/2.webp"));

        when(productImageService.reorderImages(2L, List.of(11L, 10L))).thenReturn(galleryResponse);
        mockMvc.perform(put("/api/products/2/images/order")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageIds\":[11,10]}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/products/2/images/order")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageIds\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.imageIds").exists());

        when(productImageService.deleteImage(2L, 10L)).thenReturn(galleryResponse);
        mockMvc.perform(delete("/api/products/2/images/10").with(csrf()))
                .andExpect(status().isOk());

        when(productImageService.uploadImages(eq(2L), any(), any()))
                .thenThrow(new BadRequestException("Unsupported image format."))
                .thenThrow(new MaxUploadSizeExceededException(5242880L))
                .thenThrow(new ImageStorageException("Cloudinary unavailable.", HttpStatus.SERVICE_UNAVAILABLE));

        mockMvc.perform(multipart("/api/products/2/images").file(file1).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unsupported image format."));

        mockMvc.perform(multipart("/api/products/2/images").file(file1).with(csrf()))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.status").value(413));

        mockMvc.perform(multipart("/api/products/2/images").file(file1).with(csrf()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("Cloudinary unavailable."));
    }

    @Test
    @WithMockUser(roles = "SELLER")
    void sellerCannotAccessAdminProductOrImageManagementInPhase1() throws Exception {
        MockMultipartFile file = new MockMultipartFile("files", "1.jpg", "image/jpeg", new byte[]{1, 2, 3});
        mockMvc.perform(post("/api/products")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/products/2/images").file(file).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/products/2/permanent").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotAccessAdminImageManagementEndpoints() throws Exception {
        MockMultipartFile file = new MockMultipartFile("files", "1.jpg", "image/jpeg", new byte[]{1, 2, 3});
        MockMultipartFile replace = new MockMultipartFile("file", "1.jpg", "image/jpeg", new byte[]{1, 2, 3});

        mockMvc.perform(multipart("/api/products/2/images").file(file).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/products/2/images/10")
                        .file(replace)
                        .with(req -> {
                            req.setMethod("PUT");
                            return req;
                        })
                        .with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/products/2/images/10/primary").with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/products/2/images/order")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageIds\":[10]}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/products/2/images/10").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticatedRequestsToAdminImageEndpointsReturn401() throws Exception {
        MockMultipartFile file = new MockMultipartFile("files", "1.jpg", "image/jpeg", new byte[]{1, 2, 3});
        mockMvc.perform(multipart("/api/products/2/images").file(file))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/products/2/images/10/primary"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/products/2/images/order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageIds\":[10]}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/products/2/images/10"))
                .andExpect(status().isUnauthorized());
    }

    private static ProductResponse sampleResponse(Long id, String name, String sku, boolean active) {
        return new ProductResponse(
                id,
                name,
                "Detailed product description",
                new BigDecimal("8999.00"),
                "Electronics",
                "BrandX",
                sku,
                "https://example.com/item.jpg",
                12,
                active,
                Instant.parse("2026-12-02T10:00:00Z"),
                Instant.parse("2026-12-02T10:00:00Z")
        );
    }
}
