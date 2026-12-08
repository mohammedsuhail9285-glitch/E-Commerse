package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.ProductPermanentDeleteResponse;
import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.entity.Product;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ResourceInUseException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.ProductRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

class ProductServiceTest {

    private ProductRepository productRepository;
    private OrderRepository orderRepository;
    private ProductService productService;

    @BeforeEach
    void setUp() {
        productRepository = mock(ProductRepository.class);
        orderRepository = mock(OrderRepository.class);
        productService = new ProductService(productRepository, orderRepository);
    }

    @Test
    void createProductNormalizesSkuAndSavesActiveProduct() {
        ProductRequest request = new ProductRequest(
                " Wireless Mouse ",
                "Ergonomic wireless mouse",
                new BigDecimal("1999.00"),
                " Electronics ",
                " Logitech ",
                " elc-log-01 ",
                "https://example.com/mouse.jpg",
                15,
                null
        );

        when(productRepository.existsBySkuIgnoreCase("ELC-LOG-01")).thenReturn(false);
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> {
            Product saved = invocation.getArgument(0);
            saved.setId(1L);
            saved.setCreatedAt(Instant.now());
            saved.setUpdatedAt(Instant.now());
            return saved;
        });

        ProductResponse response = productService.createProduct(request);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.name()).isEqualTo("Wireless Mouse");
        assertThat(response.sku()).isEqualTo("ELC-LOG-01");
        assertThat(response.active()).isTrue();
        assertThat(response.price()).isEqualByComparingTo("1999.00");
    }

    @Test
    void createProductThrowsDuplicateExceptionWhenSkuAlreadyExists() {
        ProductRequest request = new ProductRequest(
                "Keyboard",
                "Mechanical keyboard",
                new BigDecimal("4999.00"),
                "Electronics",
                "Keychron",
                "elc-key-01",
                null,
                10,
                true
        );

        when(productRepository.existsBySkuIgnoreCase("ELC-KEY-01")).thenReturn(true);

        assertThatThrownBy(() -> productService.createProduct(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("ELC-KEY-01");
    }

    @Test
    void getProductByIdHidesInactiveProductWhenIncludeInactiveIsFalse() {
        Product inactive = buildSampleProduct(5L, "Old Speaker", "AUD-OLD-01", false);
        when(productRepository.findById(5L)).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> productService.getProductById(5L, false))
                .isInstanceOf(ResourceNotFoundException.class);

        ProductResponse adminView = productService.getProductById(5L, true);
        assertThat(adminView.active()).isFalse();
        assertThat(adminView.id()).isEqualTo(5L);
    }

    @Test
    void updateProductRejectsSkuOwnedByAnotherProduct() {
        Product existing = buildSampleProduct(10L, "Headphones", "AUD-01", true);
        when(productRepository.findById(10L)).thenReturn(Optional.of(existing));
        when(productRepository.existsBySkuIgnoreCaseAndIdNot("AUD-02", 10L)).thenReturn(true);

        ProductRequest updateRequest = new ProductRequest(
                "Headphones Updated",
                "Updated desc",
                new BigDecimal("5499.00"),
                "Audio",
                "Sony",
                "aud-02",
                null,
                8,
                true
        );

        assertThatThrownBy(() -> productService.updateProduct(10L, updateRequest))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("AUD-02");
    }

    @Test
    void deactivateProductSetsActiveToFalseWithoutDeleting() {
        Product existing = buildSampleProduct(7L, "Smartwatch", "WRB-07", true);
        when(productRepository.findById(7L)).thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductResponse response = productService.deactivateProduct(7L);

        assertThat(response.active()).isFalse();
        verify(productRepository).save(existing);
    }

    @Test
    @SuppressWarnings("unchecked")
    void getProductsReturnsPagedResultsAndValidatesSortField() {
        Product item = buildSampleProduct(1L, "Laptop Bag", "ACC-01", true);
        when(productRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(item)));

        PagedResponse<ProductResponse> result = productService.getProducts(
                "Bag",
                "Accessories",
                null,
                false,
                "price",
                "asc",
                0,
                12
        );

        assertThat(result.content()).hasSize(1);
        assertThat(result.totalElements()).isEqualTo(1L);

        assertThatThrownBy(() -> productService.getProducts(
                null, null, null, false, "invalidField", "asc", 0, 12
        )).isInstanceOf(BadRequestException.class);
    }

    @Test
    void permanentlyDeleteProductRemovesUnreferencedProduct() {
        Product existing = buildSampleProduct(11L, "Desk Lamp", "HOM-11", false);
        when(productRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(existing));
        when(orderRepository.countOrderItemReferences(11L)).thenReturn(0L);

        ProductPermanentDeleteResponse result = productService.permanentlyDeleteProduct(11L);

        assertThat(result.deleted()).isTrue();
        assertThat(result.id()).isEqualTo(11L);
        assertThat(result.sku()).isEqualTo("HOM-11");
        verify(productRepository).delete(existing);
        verify(productRepository).flush();
    }

    @Test
    void permanentlyDeleteProductRejectsInvalidIdMissingProductAndOrderReferences() {
        assertThatThrownBy(() -> productService.permanentlyDeleteProduct(0L))
                .isInstanceOf(BadRequestException.class);

        when(productRepository.findByIdForUpdate(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> productService.permanentlyDeleteProduct(404L))
                .isInstanceOf(ResourceNotFoundException.class);

        Product referenced = buildSampleProduct(12L, "Mechanical Keyboard", "ELC-12", true);
        when(productRepository.findByIdForUpdate(12L)).thenReturn(Optional.of(referenced));
        when(orderRepository.countOrderItemReferences(12L)).thenReturn(3L);

        assertThatThrownBy(() -> productService.permanentlyDeleteProduct(12L))
                .isInstanceOf(ResourceInUseException.class)
                .hasMessageContaining("referenced by existing customer orders")
                .hasMessageContaining("Deactivate");
        verify(productRepository, org.mockito.Mockito.never()).delete(any(Product.class));

        Product concurrentRace = buildSampleProduct(13L, "USB Hub", "ELC-13", true);
        when(productRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(concurrentRace));
        when(orderRepository.countOrderItemReferences(13L)).thenReturn(0L);
        org.mockito.Mockito.doThrow(new DataIntegrityViolationException("fk_order_item_product"))
                .when(productRepository).flush();

        assertThatThrownBy(() -> productService.permanentlyDeleteProduct(13L))
                .isInstanceOf(ResourceInUseException.class)
                .hasMessageContaining("Deactivate");
    }

    private static Product buildSampleProduct(Long id, String name, String sku, boolean active) {
        Product p = new Product();
        p.setId(id);
        p.setName(name);
        p.setDescription("Sample description");
        p.setPrice(new BigDecimal("2999.00"));
        p.setCategory("Accessories");
        p.setBrand("BrandX");
        p.setSku(sku);
        p.setStockQuantity(10);
        p.setActive(active);
        p.setCreatedAt(Instant.now());
        p.setUpdatedAt(Instant.now());
        return p;
    }
}
