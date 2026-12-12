package com.ecommerce.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.ecommerce.dto.CreateOrderRequest;
import com.ecommerce.dto.OrderItemRequest;
import com.ecommerce.dto.ShippingAddressRequest;
import com.ecommerce.entity.BusinessType;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductApprovalStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.entity.User;
import com.ecommerce.exception.InsufficientStockException;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.testsupport.LocalPostgresPhase7aSupport;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@EnabledIfEnvironmentVariable(named = "PHASE7A_POSTGRES_TESTS", matches = "true")
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.seed.enabled=false",
        "app.orders.sequence-init=false",
        "app.security.admin-init=false",
        "app.payments.expiration-job-enabled=false"
})
class PostgresStockConcurrencyTest {

    @DynamicPropertySource
    static void configureDedicatedPostgres(DynamicPropertyRegistry registry) {
        LocalPostgresPhase7aSupport.resetDedicatedTestSchema();
        registry.add("spring.datasource.url", LocalPostgresPhase7aSupport::requiredUrl);
        registry.add("spring.datasource.username", LocalPostgresPhase7aSupport::requiredUsername);
        registry.add("spring.datasource.password", LocalPostgresPhase7aSupport::requiredPassword);
        registry.add("spring.jpa.database", () -> "POSTGRESQL");
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired
    private OrderService orderService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private SellerRepository sellerRepository;

    @Autowired
    private UserRepository userRepository;

    @AfterAll
    static void resetDatabaseAfterTest() {
        LocalPostgresPhase7aSupport.resetDedicatedTestSchema();
    }

    @Test
    void concurrentCheckoutCannotOversellOneUnitOnPostgres() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");

        User sellerUser = new User();
        sellerUser.setFullName("Phase 7A Stock Seller");
        sellerUser.setEmail("phase7a-stock-seller-" + suffix + "@example.test");
        sellerUser.setPasswordHash("test-password-hash");
        sellerUser.setRole(Role.SELLER);
        sellerUser.setActive(true);
        sellerUser = userRepository.saveAndFlush(sellerUser);

        Seller seller = new Seller();
        seller.setUser(sellerUser);
        seller.setShopName("Phase 7A Stock Shop");
        seller.setSlug("phase7a-stock-" + suffix);
        seller.setBusinessName("Phase 7A Stock Shop");
        seller.setBusinessType(BusinessType.PROPRIETORSHIP);
        seller.setCity("Coimbatore");
        seller.setState("Tamil Nadu");
        seller.setServiceCities("Coimbatore");
        seller.setApprovalStatus(SellerApprovalStatus.APPROVED);
        seller.setActive(true);
        seller.setHouseSeller(false);
        seller.setCommissionRate(new BigDecimal("0.00"));
        seller = sellerRepository.saveAndFlush(seller);

        Product product = new Product();
        product.setSeller(seller);
        product.setName("Phase 7A One-Unit Product");
        product.setDescription("PostgreSQL stock concurrency fixture");
        product.setPrice(new BigDecimal("499.00"));
        product.setCategory("Test");
        product.setBrand("Phase7A");
        product.setSku("PHASE7A-STOCK-" + suffix);
        product.setStockQuantity(1);
        product.setActive(true);
        product.setApprovalStatus(ProductApprovalStatus.APPROVED);
        product = productRepository.saveAndFlush(product);

        Long productId = product.getId();
        var pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Boolean>> checkouts = List.of(
                    () -> placeOneUnitCheckout(productId, "phase7a-stock-a-" + suffix),
                    () -> placeOneUnitCheckout(productId, "phase7a-stock-b-" + suffix)
            );

            long successes = pool.invokeAll(checkouts).stream()
                    .filter(future -> {
                        try {
                            return future.get();
                        } catch (Exception exception) {
                            throw new RuntimeException(exception);
                        }
                    }).count();

            assertEquals(1, successes, "Exactly one checkout may consume the final stock unit.");
            assertEquals(
                    0,
                    productRepository.findById(productId).orElseThrow().getStockQuantity(),
                    "Final persisted stock must be zero."
            );
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }

    }

    private boolean placeOneUnitCheckout(Long productId, String idempotencyKey) {
        try {
            orderService.placeOrder(new CreateOrderRequest(
                    idempotencyKey,
                    "Phase 7A Buyer",
                    "phase7a-buyer-" + UUID.randomUUID() + "@example.test",
                    "+919999999999",
                    new ShippingAddressRequest(
                            "1 Test Street",
                            null,
                            "Coimbatore",
                            "Tamil Nadu",
                            "641001",
                            "India"
                    ),
                    List.of(new OrderItemRequest(productId, 1)),
                    PaymentMethod.COD
            ));
            return true;
        } catch (InsufficientStockException expected) {
            return false;
        }
    }
}
