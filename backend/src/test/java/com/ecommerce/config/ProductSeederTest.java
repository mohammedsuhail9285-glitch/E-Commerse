package com.ecommerce.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.entity.Product;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.SellerRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ProductSeederTest {

    @Test
    void runSeedsProductsWithDefaultHouseSellerWhenCatalogIsEmpty() {
        ProductRepository productRepository = mock(ProductRepository.class);
        SellerRepository sellerRepository = mock(SellerRepository.class, CALLS_REAL_METHODS);

        Seller houseSeller = new Seller();
        houseSeller.setId(1L);
        houseSeller.setShopName(Seller.HOUSE_SELLER_NAME);
        houseSeller.setSlug(Seller.HOUSE_SELLER_SLUG);
        houseSeller.setHouseSeller(true);
        houseSeller.setApprovalStatus(SellerApprovalStatus.APPROVED);
        houseSeller.setActive(true);

        when(productRepository.count()).thenReturn(0L);
        when(sellerRepository.findFirstByHouseSellerTrueOrderByIdAsc()).thenReturn(Optional.of(houseSeller));

        ProductSeeder seeder = new ProductSeeder(productRepository, sellerRepository);
        seeder.run();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Product>> captor = ArgumentCaptor.forClass(List.class);
        verify(productRepository).saveAll(captor.capture());

        List<Product> seeded = captor.getValue();
        assertThat(seeded).hasSize(8);
        assertThat(seeded).allSatisfy(product -> {
            assertThat(product.getSeller()).isSameAs(houseSeller);
            assertThat(product.getActive()).isTrue();
        });
    }

    @Test
    void runSkipsSeedingWhenExistingProductsArePresent() {
        ProductRepository productRepository = mock(ProductRepository.class);
        SellerRepository sellerRepository = mock(SellerRepository.class);
        when(productRepository.count()).thenReturn(5L);

        ProductSeeder seeder = new ProductSeeder(productRepository, sellerRepository);
        seeder.run();

        verify(productRepository, never()).saveAll(anyList());
        verify(sellerRepository, never()).findFirstByHouseSellerTrueOrderByIdAsc();
    }
}
