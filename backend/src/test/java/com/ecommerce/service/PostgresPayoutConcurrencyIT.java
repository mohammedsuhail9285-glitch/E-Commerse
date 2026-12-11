package com.ecommerce.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ecommerce.dto.CreateSellerPayoutRequest;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.User;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.repository.UserRepository;
import java.math.BigDecimal;
import java.net.URI;
import java.sql.Connection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.jdbc.core.JdbcTemplate;

/** Optional real-PostgreSQL race test. It refuses non-loopback URLs and removes its own fixture rows. */
@EnabledIfEnvironmentVariable(named = "PHASE4_POSTGRES_TESTS", matches = "true")
@SpringBootTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=validate",
        "app.seed.enabled=false", "app.orders.sequence-init=false",
        "app.security.admin-init=false", "app.payments.expiration-job-enabled=false"
})
class PostgresPayoutConcurrencyIT {
    @DynamicPropertySource
    static void localDatabaseOnly(DynamicPropertyRegistry registry) {
        String url = System.getenv("PHASE4_TEST_DB_URL");
        String username = System.getenv("PHASE4_TEST_DB_USERNAME");
        String password = System.getenv("PHASE4_TEST_DB_PASSWORD");
        if (url == null || !url.matches("jdbc:postgresql://(localhost|127\\.0\\.0\\.1)(:[0-9]+)?/ecommerce_db(?:\\?.*)?")) {
            throw new IllegalStateException("PostgreSQL concurrency tests require the verified local ecommerce_db URL.");
        }
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> username == null ? "postgres" : username);
        registry.add("spring.datasource.password", () -> password == null ? "" : password);
    }

    @Autowired SellerFinancialService financialService;
    @Autowired SellerRepository sellerRepository;
    @Autowired UserRepository userRepository;
    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void concurrentApprovalsCannotReserveMoreThanAvailableOnLocalPostgres() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            String jdbcUrl = connection.getMetaData().getURL();
            Assumptions.assumeTrue(jdbcUrl.contains("localhost") || jdbcUrl.contains("127.0.0.1"),
                    "Refusing to run financial fixtures against a non-loopback database.");
        }
        User admin = userRepository.findFirstByRole(Role.ADMIN).orElse(null);
        Assumptions.assumeTrue(admin != null && Boolean.TRUE.equals(admin.getActive()),
                "A preexisting active local administrator account is required; the test creates none.");

        String suffix = UUID.randomUUID().toString().replace("-", "");
        Seller seller = new Seller();
        seller.setShopName("Temporary payout concurrency fixture");
        seller.setSlug("phase4-test-" + suffix);
        seller.setCity("Test");
        seller.setState("Test");
        seller = sellerRepository.saveAndFlush(seller);
        Long sellerId = seller.getId();
        String adjustmentReference = "pg-concurrency-" + suffix;
        String requestA = "pg-payout-a-" + suffix;
        String requestB = "pg-payout-b-" + suffix;
        try {
            financialService.recordAdjustment(sellerId, new BigDecimal("100.00"), adjustmentReference,
                    "Temporary PostgreSQL concurrency test fixture", admin.getId());
            BigDecimal each = new BigDecimal("60.00");
            Long payoutA = financialService.createPayout(sellerId,
                    new CreateSellerPayoutRequest(sellerId, each, requestA), admin.getId()).getId();
            Long payoutB = financialService.createPayout(sellerId,
                    new CreateSellerPayoutRequest(sellerId, each, requestB), admin.getId()).getId();

            var pool = Executors.newFixedThreadPool(2);
            try {
                List<Callable<Boolean>> approvals = List.of(
                        () -> approveOrDecline(payoutA, admin.getId()),
                        () -> approveOrDecline(payoutB, admin.getId()));
                long approved = pool.invokeAll(approvals).stream()
                        .filter(future -> {
                            try { return future.get(); }
                            catch (Exception failure) { throw new RuntimeException(failure); }
                        }).count();
                assertEquals(1, approved, "Only one 60 INR payout can be reserved from 100 INR.");
                assertTrue(financialService.getBalance(sellerId).availableEarnings().compareTo(BigDecimal.ZERO) >= 0);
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
        try { financialService.approvePayout(payoutId, adminId); return true; }
        catch (IllegalArgumentException | IllegalStateException expected) { return false; }
    }
}
