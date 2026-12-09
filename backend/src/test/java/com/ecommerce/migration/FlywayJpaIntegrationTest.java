package com.ecommerce.migration;

import static org.assertj.core.api.Assertions.assertThat;

import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.entity.BusinessType;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.SellerKycDocumentRepository;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.service.ProductService;
import java.math.BigDecimal;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Verifies full Spring Boot startup with Flyway V1+V2+V3 execution, Hibernate schema validation
 * ({@code ddl-auto=validate}), {@code ProductSeeder}, and {@code ProductService} on an isolated
 * in-memory database.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:shopsphere_flyway_jpa;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.database=H2",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true",
        "spring.flyway.baseline-on-migrate=false",
        "app.seed.enabled=true",
        "app.orders.sequence-init=false",
        "app.security.admin-init=false",
        "app.payments.expiration-job-enabled=false"
})
class FlywayJpaIntegrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private SellerRepository sellerRepository;

    @Autowired
    private SellerKycDocumentRepository sellerKycDocumentRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductService productService;

    @Test
    void freshDatabaseRunsV1ToV3ValidatesJpaSchemaAndAssociatesSeededAndCreatedProducts() {
        assertThat(flyway.info().applied()).hasSize(3);

        Seller defaultSeller = sellerRepository.resolveDefaultHouseSeller();
        assertThat(defaultSeller.getShopName()).isEqualTo("ShopSphere Direct");
        assertThat(defaultSeller.getSlug()).isEqualTo("shopsphere-direct");
        assertThat(defaultSeller.getApprovalStatus()).isEqualTo(SellerApprovalStatus.APPROVED);
        assertThat(defaultSeller.getHouseSeller()).isTrue();
        assertThat(defaultSeller.getActive()).isTrue();
        assertThat(defaultSeller.getOwnerName()).isEqualTo("ShopSphere Operations");
        assertThat(defaultSeller.getBusinessName()).isEqualTo("ShopSphere Direct");
        assertThat(defaultSeller.getBusinessType()).isEqualTo(BusinessType.PRIVATE_LIMITED);
        assertThat(defaultSeller.getServiceCities()).isEqualTo("Pollachi, Coimbatore");
        assertThat(defaultSeller.getCommissionRate()).isEqualByComparingTo("0.00");
        assertThat(sellerKycDocumentRepository.count()).isZero();

        List<Product> seededProducts = productRepository.findByActiveTrue();
        assertThat(seededProducts).hasSize(8);
        assertThat(seededProducts).allSatisfy(product ->
                assertThat(product.getSeller().getId()).isEqualTo(defaultSeller.getId())
        );

        ProductResponse created = productService.createProduct(new ProductRequest(
                "Coimbatore Filter Coffee Maker",
                "Stainless steel South Indian filter coffee brewer",
                new BigDecimal("1299.00"),
                "Home & Kitchen",
                "ShopSphere",
                "HMK-CBE-CF01",
                "https://example.com/coffee.jpg",
                15,
                true
        ));
        assertThat(created.id()).isNotNull();

        Product persisted = productRepository.findById(created.id()).orElseThrow();
        assertThat(persisted.getSeller().getId()).isEqualTo(defaultSeller.getId());
    }
}
