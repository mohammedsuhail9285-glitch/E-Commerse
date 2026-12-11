package com.ecommerce.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.CoreMigrationType;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;

/**
 * Verifies Phase 0 Flyway migration safety on an isolated pre-existing ShopSphere 1.0 schema
 * (simulating Neon PostgreSQL baseline-on-migrate) without touching any external database.
 */
class FlywayMigrationAndBackfillTest {

    @Test
    void baselinesExistingShopSphere1SchemaAndBackfillsProductsWithoutLosingIdsOrHistory() throws Exception {
        String jdbcUrl = "jdbc:h2:mem:shopsphere_legacy_" + UUID.randomUUID()
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";

        try (Connection conn = DriverManager.getConnection(jdbcUrl, "sa", "")) {
            executeScript(conn, loadResource("db/migration/V1__baseline_shopsphere_1_schema.sql"));

            try (Statement stmt = conn.createStatement()) {
                stmt.execute("""
                        INSERT INTO users (id, full_name, email, phone, password_hash, role, active, token_version, created_at, updated_at)
                        VALUES
                          (1, 'Admin User', 'admin@shopsphere.test', '+919999900001', '$2a$10$hashadmin', 'ADMIN', TRUE, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                          (10, 'Kavya Nair', 'kavya@shopsphere.test', '+919999900010', '$2a$10$hashcust', 'CUSTOMER', TRUE, 4, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """);

                stmt.execute("""
                        INSERT INTO products (id, name, description, price, category, brand, sku, image_url, stock_quantity, active, created_at, updated_at)
                        VALUES
                          (101, 'Legacy Headphones', 'Over-ear wireless headphones', 2499.00, 'Audio', 'Sony', 'LEG-101', 'https://example.com/101.jpg', 12, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                          (102, 'Archived Mouse', 'Discontinued wired mouse', 799.00, 'Electronics', 'Logitech', 'LEG-102', 'https://example.com/102.jpg', 0, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """);

                stmt.execute("""
                        INSERT INTO product_images (id, product_id, image_url, storage_public_id, alt_text, display_order, is_primary, created_at)
                        VALUES
                          (501, 101, 'https://example.com/101.jpg', 'shopsphere/products/product-101/main', 'Legacy Headphones', 0, TRUE, CURRENT_TIMESTAMP)
                        """);

                stmt.execute("""
                        INSERT INTO orders (
                            id, order_number, idempotency_key, user_id,
                            customer_name, customer_email, customer_phone,
                            address_line_1, address_line_2, city, state, postal_code, country,
                            total_units, subtotal_amount, total_amount,
                            status, payment_method, payment_status, paid_at, created_at, updated_at
                        ) VALUES (
                            201, 'ORD-100001', 'idem-legacy-201', 10,
                            'Kavya Nair', 'kavya@shopsphere.test', '+919999900010',
                            '12 Race Course Road', NULL, 'Coimbatore', 'Tamil Nadu', '641018', 'India',
                            2, 4998.00, 4998.00,
                            'DELIVERED', 'RAZORPAY', 'PAID', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
                        )
                        """);

                stmt.execute("""
                        INSERT INTO order_items (
                            id, order_id, product_id, product_name, product_sku, product_brand,
                            product_image_url, unit_price, quantity, line_subtotal
                        ) VALUES (
                            301, 201, 101, 'Legacy Headphones', 'LEG-101', 'Sony',
                            'https://example.com/101.jpg', 2499.00, 2, 4998.00
                        )
                        """);

                stmt.execute("""
                        INSERT INTO payments (
                            id, order_id, provider, payment_method, razorpay_order_id, razorpay_payment_id,
                            razorpay_signature, amount_inr, amount_paise, currency, status, verified_at, created_at, updated_at
                        ) VALUES (
                            401, 201, 'RAZORPAY', 'RAZORPAY', 'order_legacy_201', 'pay_legacy_201',
                            'sig_legacy_201', 4998.00, 499800, 'INR', 'PAID', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
                        )
                        """);
            }

            Flyway flyway = Flyway.configure()
                    .dataSource(jdbcUrl, "sa", "")
                    .locations("classpath:db/migration")
                    .baselineOnMigrate(true)
                    .baselineVersion("1")
                    .baselineDescription("Baseline ShopSphere 1.0 schema")
                    .validateOnMigrate(true)
                    .load();

            var firstRun = flyway.migrate();
            assertThat(firstRun.migrationsExecuted).isEqualTo(9);

            MigrationInfo[] applied = flyway.info().applied();
            assertThat(applied).hasSize(10);
            assertThat(applied[0].getVersion().getVersion()).isEqualTo("1");
            assertThat(applied[0].getType()).isEqualTo(CoreMigrationType.BASELINE);
            assertThat(applied[1].getVersion().getVersion()).isEqualTo("2");
            assertThat(applied[1].getType()).isEqualTo(CoreMigrationType.SQL);
            assertThat(applied[2].getVersion().getVersion()).isEqualTo("3");
            assertThat(applied[2].getType()).isEqualTo(CoreMigrationType.SQL);
            assertThat(applied[3].getVersion().getVersion()).isEqualTo("4");
            assertThat(applied[3].getType()).isEqualTo(CoreMigrationType.SQL);
            assertThat(applied[4].getVersion().getVersion()).isEqualTo("5");
            assertThat(applied[4].getType()).isEqualTo(CoreMigrationType.SQL);
            assertThat(applied[5].getVersion().getVersion()).isEqualTo("6");
            assertThat(applied[5].getType()).isEqualTo(CoreMigrationType.SQL);
            assertThat(applied[6].getVersion().getVersion()).isEqualTo("7");
            assertThat(applied[6].getType()).isEqualTo(CoreMigrationType.SQL);
            assertThat(applied[7].getVersion().getVersion()).isEqualTo("8");
            assertThat(applied[7].getType()).isEqualTo(CoreMigrationType.SQL);
            assertThat(applied[8].getVersion().getVersion()).isEqualTo("9");
            assertThat(applied[8].getType()).isEqualTo(CoreMigrationType.SQL);
            assertThat(applied[9].getVersion().getVersion()).isEqualTo("10");
            assertThat(applied[9].getType()).isEqualTo(CoreMigrationType.SQL);
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM information_schema.tables "
                    + "WHERE table_name IN ('product_reviews', 'notifications')");
                 ResultSet rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(2);
            }

            Long defaultSellerId;
            try (PreparedStatement ps = conn.prepareStatement(
                    """
                    SELECT id, shop_name, slug, approval_status, house_seller, active, commission_rate,
                           owner_name, business_name, business_type, service_cities
                    FROM sellers WHERE slug = 'shopsphere-direct'
                    """
            ); ResultSet rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                defaultSellerId = rs.getLong("id");
                assertThat(rs.getString("shop_name")).isEqualTo("ShopSphere Direct");
                assertThat(rs.getString("approval_status")).isEqualTo("APPROVED");
                assertThat(rs.getBoolean("house_seller")).isTrue();
                assertThat(rs.getBoolean("active")).isTrue();
                assertThat(rs.getBigDecimal("commission_rate")).isEqualByComparingTo("0.00");
                assertThat(rs.getString("owner_name")).isEqualTo("ShopSphere Operations");
                assertThat(rs.getString("business_name")).isEqualTo("ShopSphere Direct");
                assertThat(rs.getString("business_type")).isEqualTo("PRIVATE_LIMITED");
                assertThat(rs.getString("service_cities")).isEqualTo("Pollachi, Coimbatore");
                assertThat(rs.next()).isFalse();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, sku, stock_quantity, active, seller_id, approval_status FROM products ORDER BY id ASC"
            ); ResultSet rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getLong("id")).isEqualTo(101L);
                assertThat(rs.getString("sku")).isEqualTo("LEG-101");
                assertThat(rs.getInt("stock_quantity")).isEqualTo(12);
                assertThat(rs.getBoolean("active")).isTrue();
                assertThat(rs.getLong("seller_id")).isEqualTo(defaultSellerId);
                assertThat(rs.getString("approval_status")).isEqualTo("APPROVED");

                assertThat(rs.next()).isTrue();
                assertThat(rs.getLong("id")).isEqualTo(102L);
                assertThat(rs.getString("sku")).isEqualTo("LEG-102");
                assertThat(rs.getInt("stock_quantity")).isEqualTo(0);
                assertThat(rs.getBoolean("active")).isFalse();
                assertThat(rs.getLong("seller_id")).isEqualTo(defaultSellerId);
                assertThat(rs.getString("approval_status")).isEqualTo("APPROVED");
                assertThat(rs.next()).isFalse();
            }

            assertSingleCount(conn, "SELECT COUNT(*) FROM users WHERE id IN (1, 10)", 2L);
            assertSingleCount(conn, "SELECT token_version FROM users WHERE id = 10", 4L);
            assertSingleCount(conn, "SELECT COUNT(*) FROM product_images WHERE id = 501 AND product_id = 101", 1L);
            assertSingleCount(conn, "SELECT COUNT(*) FROM orders WHERE id = 201 AND order_number = 'ORD-100001' AND status = 'DELIVERED'", 1L);
            assertSingleCount(conn, "SELECT COUNT(*) FROM order_items WHERE id = 301 AND order_id = 201 AND product_id = 101", 1L);
            assertSingleCount(conn, "SELECT COUNT(*) FROM payments WHERE id = 401 AND order_id = 201 AND razorpay_payment_id = 'pay_legacy_201' AND manual_review_required = FALSE", 1L);
            assertSingleCount(conn, "SELECT COUNT(*) FROM seller_kyc_documents", 0L);

            Long backfilledSellerOrderId;
            try (PreparedStatement ps = conn.prepareStatement(
                    """
                    SELECT id, parent_order_id, seller_id, sub_order_number, seller_name_snapshot,
                           status, total_units, subtotal_amount, commission_rate, commission_amount, net_seller_amount
                    FROM seller_orders WHERE parent_order_id = 201
                    """
            ); ResultSet rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                backfilledSellerOrderId = rs.getLong("id");
                assertThat(rs.getLong("parent_order_id")).isEqualTo(201L);
                assertThat(rs.getLong("seller_id")).isEqualTo(defaultSellerId);
                assertThat(rs.getString("sub_order_number")).isEqualTo("ORD-100001-S1");
                assertThat(rs.getString("seller_name_snapshot")).isEqualTo("ShopSphere Direct");
                assertThat(rs.getString("status")).isEqualTo("DELIVERED");
                assertThat(rs.getInt("total_units")).isEqualTo(2);
                assertThat(rs.getBigDecimal("subtotal_amount")).isEqualByComparingTo("4998.00");
                assertThat(rs.getBigDecimal("commission_rate")).isEqualByComparingTo("0.00");
                assertThat(rs.getBigDecimal("commission_amount")).isEqualByComparingTo("0.00");
                assertThat(rs.getBigDecimal("net_seller_amount")).isEqualByComparingTo("4998.00");
                assertThat(rs.next()).isFalse();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT seller_order_id, seller_id, seller_name FROM order_items WHERE id = 301"
            ); ResultSet rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getLong("seller_order_id")).isEqualTo(backfilledSellerOrderId);
                assertThat(rs.getLong("seller_id")).isEqualTo(defaultSellerId);
                assertThat(rs.getString("seller_name")).isEqualTo("ShopSphere Direct");
            }

            // Enforce NOT NULL and foreign key constraints after V5 backfill
            try (Statement stmt = conn.createStatement()) {
                assertThatThrownBy(() -> stmt.execute("""
                        INSERT INTO order_items (order_id, product_id, product_name, product_sku, product_brand, unit_price, quantity, line_subtotal)
                        VALUES (201, 101, 'Missing Split Link', 'LEG-101', 'Sony', 100.00, 1, 100.00)
                        """))
                        .isInstanceOf(SQLException.class);
            }

            // Enforce NOT NULL and foreign key constraints after backfill
            try (Statement stmt = conn.createStatement()) {
                assertThatThrownBy(() -> stmt.execute("""
                        INSERT INTO products (name, description, price, category, brand, sku, stock_quantity, active, seller_id, created_at, updated_at)
                        VALUES ('Orphan', 'Missing seller', 100.00, 'Audio', 'Brand', 'ORPHAN-1', 1, TRUE, NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """))
                        .isInstanceOf(SQLException.class);

                assertThatThrownBy(() -> stmt.execute("""
                        INSERT INTO products (name, description, price, category, brand, sku, stock_quantity, active, seller_id, created_at, updated_at)
                        VALUES ('Invalid FK', 'Unknown seller', 100.00, 'Audio', 'Brand', 'BADFK-1', 1, TRUE, 99999, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """))
                        .isInstanceOf(SQLException.class);
            }

            // Re-running Flyway must be a safe no-op
            var secondRun = flyway.migrate();
            assertThat(secondRun.migrationsExecuted).isEqualTo(0);
        }
    }

    private static String loadResource(String path) throws Exception {
        try (InputStream in = FlywayMigrationAndBackfillTest.class.getClassLoader().getResourceAsStream(path)) {
            assertThat(in).as("Classpath resource %s", path).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void executeScript(Connection conn, String sql) throws SQLException {
        for (String raw : sql.split(";")) {
            String statement = raw.strip();
            if (statement.isEmpty()) {
                continue;
            }
            // Strip leading SQL comment lines before checking empty statements
            String withoutComments = statement.replaceAll("(?m)^--.*$", "").strip();
            if (withoutComments.isEmpty()) {
                continue;
            }
            try (Statement stmt = conn.createStatement()) {
                stmt.execute(statement);
            }
        }
    }

    private static void assertSingleCount(Connection conn, String sql, long expected) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getLong(1)).isEqualTo(expected);
        }
    }
}
