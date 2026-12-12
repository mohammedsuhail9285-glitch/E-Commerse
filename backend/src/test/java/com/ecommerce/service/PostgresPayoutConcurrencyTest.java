package com.ecommerce.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ecommerce.dto.CreateSellerPayoutRequest;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.User;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.testsupport.LocalPostgresPhase7aSupport;
import java.math.BigDecimal;
import java.sql.Connection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Real-PostgreSQL race test limited to the dedicated shopsphere_phase7a_test database. */
@EnabledIfEnvironmentVariable(named = "PHASE7A_POSTGRES_TESTS", matches = "true")
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.seed.enabled=false",
        "app.orders.sequence-init=false",
        "app.security.admin-init=false",
        "app.payments.expiration-job-enabled=false"
})
class PostgresPayoutConcurrencyTest {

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
    private SellerFinancialService financialService;

    @Autowired
    private SellerRepository sellerRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterAll
    static void resetDatabaseAfterTest() {
        LocalPostgresPhase7aSupport.resetDedicatedTestSchema();
    }

    @Test
    void concurrentApprovalsCannotReserveMoreThanAvailableOnLocalPostgres() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            String jdbcUrl = connection.getMetaData().getURL();
            if (!jdbcUrl.contains("localhost") && !jdbcUrl.contains("127.0.0.1")) {
                throw new IllegalStateException("PostgreSQL payout test refused a non-loopback database.");
            }
            if (!jdbcUrl.contains("/" + LocalPostgresPhase7aSupport.TEST_DATABASE)) {
                throw new IllegalStateException("PostgreSQL payout test refused a non-dedicated database.");
            }
        }

        String suffix = UUID.randomUUID().toString().replace("-", "");
        User admin = new User();
        admin.setFullName("Phase 7A Payout Admin");
        admin.setEmail("phase7a-payout-admin-" + suffix + "@example.test");
        admin.setPasswordHash("test-password-hash");
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        admin = userRepository.saveAndFlush(admin);

        Seller seller = new Seller();
        seller.setShopName("Temporary payout concurrency fixture");
        seller.setSlug("phase7a-payout-" + suffix);
        seller.setCity("Test");
        seller.setState("Test");
        seller = sellerRepository.saveAndFlush(seller);
        Long sellerId = seller.getId();
        String adjustmentReference = "phase7a-payout-concurrency-" + suffix;
        String requestA = "phase7a-payout-a-" + suffix;
        String requestB = "phase7a-payout-b-" + suffix;
        try {
            financialService.recordAdjustment(
                    sellerId,
                    new BigDecimal("100.00"),
                    adjustmentReference,
                    "Temporary PostgreSQL 7A payout concurrency fixture",
                    admin.getId()
            );
            BigDecimal each = new BigDecimal("60.00");
            Long payoutA = financialService.createPayout(
                    sellerId,
                    new CreateSellerPayoutRequest(sellerId, each, requestA),
                    admin.getId()
            ).getId();
            Long payoutB = financialService.createPayout(
                    sellerId,
                    new CreateSellerPayoutRequest(sellerId, each, requestB),
                    admin.getId()
            ).getId();
            final Long adminId = admin.getId();

            var pool = Executors.newFixedThreadPool(2);
            try {
                List<Callable<Boolean>> approvals = List.of(
                        () -> approveOrDecline(payoutA, adminId),
                        () -> approveOrDecline(payoutB, adminId)
                );
                long approved = pool.invokeAll(approvals).stream()
                        .filter(future -> {
                            try {
                                return future.get();
                            } catch (Exception failure) {
                                throw new RuntimeException(failure);
                            }
                        }).count();
                assertEquals(1, approved, "Only one 60 INR payout can be reserved from 100 INR.");
                assertTrue(
                        financialService.getBalance(sellerId).availableEarnings()
                                .compareTo(BigDecimal.ZERO) >= 0
                );
            } finally {
                pool.shutdownNow();
                pool.awaitTermination(5, TimeUnit.SECONDS);
            }
        } finally {
            jdbcTemplate.update("delete from seller_earnings_ledger where seller_id = ?", sellerId);
            jdbcTemplate.update("delete from seller_payouts where seller_id = ?", sellerId);
            sellerRepository.deleteById(sellerId);
        }
    }

    private boolean approveOrDecline(Long payoutId, Long adminId) {
        try {
            financialService.approvePayout(payoutId, adminId);
            return true;
        } catch (IllegalArgumentException | IllegalStateException expected) {
            return false;
        }
    }
}
