package com.ecommerce.migration;

import static org.assertj.core.api.Assertions.assertThat;

import com.ecommerce.testsupport.LocalPostgresPhase7aSupport;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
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
class PostgresPhase7aMigrationTest {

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
    private javax.sql.DataSource dataSource;

    @Autowired
    private Flyway flyway;

    @AfterAll
    static void resetDatabaseAfterTest() {
        LocalPostgresPhase7aSupport.resetDedicatedTestSchema();
    }

    @Test
    void cleanPostgresDatabaseMigratesV1ThroughV10AndJpaValidates() throws Exception {
        assertThat(flyway.info().applied()).hasSize(10);
        assertThat(flyway.info().pending()).isEmpty();

        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(
                     "SELECT version(), current_database()"
             )) {
            assertThat(resultSet.next()).isTrue();
            assertThat(resultSet.getString("current_database"))
                    .isEqualTo(LocalPostgresPhase7aSupport.TEST_DATABASE);
        }

        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("""
                     SELECT COUNT(*)
                     FROM information_schema.tables
                     WHERE table_schema = 'public'
                       AND table_name IN (
                         'users','sellers','seller_kyc_documents','products','orders',
                         'order_items','seller_orders','payments','cod_collections',
                         'seller_earnings_ledger','seller_payouts','return_policies',
                         'return_requests','return_request_items','refunds',
                         'product_reviews','notifications'
                       )
                     """)) {
            assertThat(resultSet.next()).isTrue();
            assertThat(resultSet.getInt(1)).isGreaterThanOrEqualTo(17);
        }
    }
}
