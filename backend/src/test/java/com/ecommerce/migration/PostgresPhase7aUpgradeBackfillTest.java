package com.ecommerce.migration;

import static org.assertj.core.api.Assertions.assertThat;

import com.ecommerce.testsupport.LocalPostgresPhase7aSupport;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

@EnabledIfEnvironmentVariable(named = "PHASE7A_POSTGRES_TESTS", matches = "true")
class PostgresPhase7aUpgradeBackfillTest {

    @BeforeAll
    static void resetDatabase() {
        LocalPostgresPhase7aSupport.resetDedicatedTestSchema();
    }

    @AfterAll
    static void resetDatabaseAfterTest() {
        LocalPostgresPhase7aSupport.resetDedicatedTestSchema();
    }

    @Test
    void representativeV1SchemaUpgradesAndBackfillsWithoutLosingLegacyRows() throws Exception {
        String url = LocalPostgresPhase7aSupport.requiredUrl();
        String username = LocalPostgresPhase7aSupport.requiredUsername();
        String password = LocalPostgresPhase7aSupport.requiredPassword();

        try (Connection connection = DriverManager.getConnection(url, username, password);
             Statement statement = connection.createStatement()) {
            executeScript(connection, loadResource("db/migration/V1__baseline_shopsphere_1_schema.sql"));

            statement.execute("""
                    INSERT INTO users (
                        id, full_name, email, phone, password_hash, role, active,
                        token_version, created_at, updated_at
                    ) VALUES (
                        710001, 'Legacy Customer', 'legacy.phase7a@example.test',
                        '+919999999001', '$2a$10$phase7a', 'CUSTOMER', true,
                        1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
                    )
                    """);
            statement.execute("""
                    INSERT INTO products (
                        id, name, description, price, category, brand, sku,
                        image_url, stock_quantity, active, created_at, updated_at
                    ) VALUES (
                        710001, 'Phase 7A Legacy Product',
                        'Representative upgrade fixture', 1299.00,
                        'Test', 'Phase7A', 'PHASE7A-LEGACY-001',
                        'https://example.test/phase7a.jpg', 7, true,
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
                    )
                    """);
            statement.execute("""
                    INSERT INTO orders (
                        id, order_number, idempotency_key, user_id,
                        customer_name, customer_email, customer_phone,
                        address_line_1, city, state, postal_code, country,
                        total_units, subtotal_amount, total_amount,
                        status, payment_method, payment_status,
                        created_at, updated_at
                    ) VALUES (
                        710001, 'PHASE7A-LEGACY-001', 'phase7a-legacy-order',
                        710001, 'Legacy Customer', 'legacy.phase7a@example.test',
                        '+919999999001', '1 Test Street', 'Coimbatore',
                        'Tamil Nadu', '641001', 'India',
                        1, 1299.00, 1299.00,
                        'DELIVERED', 'RAZORPAY', 'PAID',
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
                    )
                    """);
            statement.execute("""
                    INSERT INTO order_items (
                        id, order_id, product_id, product_name, product_sku,
                        product_brand, product_image_url, unit_price,
                        quantity, line_subtotal
                    ) VALUES (
                        710001, 710001, 710001,
                        'Phase 7A Legacy Product', 'PHASE7A-LEGACY-001',
                        'Phase7A', 'https://example.test/phase7a.jpg',
                        1299.00, 1, 1299.00
                    )
                    """);

            Flyway flyway = Flyway.configure()
                    .dataSource(url, username, password)
                    .locations("classpath:db/migration")
                    .baselineOnMigrate(true)
                    .baselineVersion("1")
                    .validateOnMigrate(true)
                    .load();

            assertThat(flyway.migrate().migrationsExecuted).isEqualTo(9);
            assertThat(flyway.info().applied()).hasSize(10);

            try (PreparedStatement productQuery = connection.prepareStatement(
                    "SELECT p.id, p.sku, p.stock_quantity, p.seller_id, p.approval_status "
                            + "FROM products p WHERE p.id = 710001"
            ); ResultSet productRows = productQuery.executeQuery()) {
                assertThat(productRows.next()).isTrue();
                assertThat(productRows.getString("sku")).isEqualTo("PHASE7A-LEGACY-001");
                assertThat(productRows.getInt("stock_quantity")).isEqualTo(7);
                assertThat(productRows.getString("approval_status")).isEqualTo("APPROVED");
                assertThat(productRows.getLong("seller_id")).isGreaterThan(0);
            }

            try (PreparedStatement orderQuery = connection.prepareStatement(
                    "SELECT id, order_number, status FROM orders WHERE id = 710001"
            ); ResultSet orderRows = orderQuery.executeQuery()) {
                assertThat(orderRows.next()).isTrue();
                assertThat(orderRows.getString("order_number"))
                        .isEqualTo("PHASE7A-LEGACY-001");
                assertThat(orderRows.getString("status")).isEqualTo("DELIVERED");
            }

            try (PreparedStatement sellerOrderQuery = connection.prepareStatement(
                    "SELECT sub_order_number, seller_id, status "
                            + "FROM seller_orders WHERE parent_order_id = 710001"
            ); ResultSet sellerOrderRows = sellerOrderQuery.executeQuery()) {
                assertThat(sellerOrderRows.next()).isTrue();
                assertThat(sellerOrderRows.getString("sub_order_number"))
                        .isEqualTo("PHASE7A-LEGACY-001-S1");
                assertThat(sellerOrderRows.getLong("seller_id")).isGreaterThan(0);
                assertThat(sellerOrderRows.getString("status")).isEqualTo("DELIVERED");
            }

            assertThat(flyway.migrate().migrationsExecuted).isZero();
        }
    }

    private static String loadResource(String path) throws Exception {
        try (InputStream input = PostgresPhase7aUpgradeBackfillTest.class
                .getClassLoader()
                .getResourceAsStream(path)) {
            assertThat(input).as("Classpath resource %s", path).isNotNull();
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void executeScript(Connection connection, String sql) throws Exception {
        for (String raw : sql.split(";")) {
            String statementText = raw.strip();
            if (statementText.isEmpty()) {
                continue;
            }
            String withoutComments = statementText.replaceAll("(?m)^--.*$", "").strip();
            if (withoutComments.isEmpty()) {
                continue;
            }
            try (Statement statement = connection.createStatement()) {
                statement.execute(withoutComments);
            }
        }
    }
}
