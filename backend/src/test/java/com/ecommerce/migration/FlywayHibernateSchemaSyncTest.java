package com.ecommerce.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Verifies that after Flyway executes V1 through V10, starting Hibernate with {@code ddl-auto=update}
 * creates zero redundant unique constraints or duplicate indexes on {@code sellers}, {@code seller_kyc_documents},
 * and {@code products}.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:shopsphere_drift_check;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.database=H2",
        "spring.jpa.hibernate.ddl-auto=update",
        "spring.flyway.enabled=true",
        "spring.flyway.baseline-on-migrate=false",
        "app.seed.enabled=false",
        "app.orders.sequence-init=false",
        "app.security.admin-init=false",
        "app.payments.expiration-job-enabled=false"
})
@Import(FlywayHibernateSchemaSyncTest.SnapshotFlywayConfig.class)
@org.springframework.test.context.ContextConfiguration(classes = com.ecommerce.EcommerceApplication.class)
class FlywayHibernateSchemaSyncTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private SchemaSnapshotHolder snapshotHolder;

    @Test
    void hibernateUpdateCreatesNoRedundantConstraintsOrIndexesAfterFlyway() throws Exception {
        assertThat(snapshotHolder.sellersConstraintsBefore)
                .contains("uk_sellers_slug", "uk_sellers_user_id", "fk_sellers_user", "fk_sellers_reviewed_by_admin");
        assertThat(snapshotHolder.kycConstraintsBefore)
                .contains("uk_seller_kyc_seller_doc_type", "fk_seller_kyc_seller", "fk_seller_kyc_verified_by");
        assertThat(snapshotHolder.productsConstraintsBefore)
                .contains("fk_products_seller", "fk_products_moderated_by_admin", "products_approval_status_check");
        assertThat(snapshotHolder.sellerOrdersConstraintsBefore)
                .contains("uk_seller_orders_sub_order_number", "uk_seller_orders_parent_seller", "fk_seller_orders_parent_order", "fk_seller_orders_seller");
        assertThat(snapshotHolder.orderItemsConstraintsBefore)
                .contains("fk_order_items_seller_order", "fk_order_items_seller");
        assertThat(snapshotHolder.webhookEventsConstraintsBefore)
                .contains("uk_payment_webhook_events_event_id");
        assertThat(snapshotHolder.codCollectionsConstraintsBefore)
                .contains("uk_cod_collections_seller_order", "fk_cod_collections_seller_order",
                        "fk_cod_collections_collected_by_user", "cod_collections_amount_positive");

        try (Connection conn = dataSource.getConnection()) {
            List<String> sellersConstraintsAfter = querySingleColumn(conn, """
                    SELECT constraint_name FROM information_schema.table_constraints
                    WHERE LOWER(table_name) = 'sellers'
                    ORDER BY constraint_name
                    """);
            List<String> sellersIndexesAfter = querySingleColumn(conn, """
                    SELECT index_name FROM information_schema.indexes
                    WHERE LOWER(table_name) = 'sellers'
                    ORDER BY index_name
                    """);
            List<String> kycConstraintsAfter = querySingleColumn(conn, """
                    SELECT constraint_name FROM information_schema.table_constraints
                    WHERE LOWER(table_name) = 'seller_kyc_documents'
                    ORDER BY constraint_name
                    """);
            List<String> kycIndexesAfter = querySingleColumn(conn, """
                    SELECT index_name FROM information_schema.indexes
                    WHERE LOWER(table_name) = 'seller_kyc_documents'
                    ORDER BY index_name
                    """);
            List<String> productsConstraintsAfter = querySingleColumn(conn, """
                    SELECT constraint_name FROM information_schema.table_constraints
                    WHERE LOWER(table_name) = 'products'
                    ORDER BY constraint_name
                    """);
            List<String> productsIndexesAfter = querySingleColumn(conn, """
                    SELECT index_name FROM information_schema.indexes
                    WHERE LOWER(table_name) = 'products'
                    ORDER BY index_name
                    """);
            List<String> sellerOrdersConstraintsAfter = querySingleColumn(conn, """
                    SELECT constraint_name FROM information_schema.table_constraints
                    WHERE LOWER(table_name) = 'seller_orders'
                    ORDER BY constraint_name
                    """);
            List<String> sellerOrdersIndexesAfter = querySingleColumn(conn, """
                    SELECT index_name FROM information_schema.indexes
                    WHERE LOWER(table_name) = 'seller_orders'
                    ORDER BY index_name
                    """);
            List<String> orderItemsConstraintsAfter = querySingleColumn(conn, """
                    SELECT constraint_name FROM information_schema.table_constraints
                    WHERE LOWER(table_name) = 'order_items'
                    ORDER BY constraint_name
                    """);
            List<String> orderItemsIndexesAfter = querySingleColumn(conn, """
                    SELECT index_name FROM information_schema.indexes
                    WHERE LOWER(table_name) = 'order_items'
                    ORDER BY index_name
                    """);
            List<String> paymentsConstraintsAfter = querySingleColumn(conn, """
                    SELECT constraint_name FROM information_schema.table_constraints
                    WHERE LOWER(table_name) = 'payments'
                    ORDER BY constraint_name
                    """);
            List<String> paymentsIndexesAfter = querySingleColumn(conn, """
                    SELECT index_name FROM information_schema.indexes
                    WHERE LOWER(table_name) = 'payments'
                    ORDER BY index_name
                    """);
            List<String> webhookEventsConstraintsAfter = querySingleColumn(conn, """
                    SELECT constraint_name FROM information_schema.table_constraints
                    WHERE LOWER(table_name) = 'payment_webhook_events'
                    ORDER BY constraint_name
                    """);
            List<String> webhookEventsIndexesAfter = querySingleColumn(conn, """
                    SELECT index_name FROM information_schema.indexes
                    WHERE LOWER(table_name) = 'payment_webhook_events'
                    ORDER BY index_name
                    """);
            List<String> codCollectionsConstraintsAfter = querySingleColumn(conn, """
                    SELECT constraint_name FROM information_schema.table_constraints
                    WHERE LOWER(table_name) = 'cod_collections'
                    ORDER BY constraint_name
                    """);
            List<String> codCollectionsIndexesAfter = querySingleColumn(conn, """
                    SELECT index_name FROM information_schema.indexes
                    WHERE LOWER(table_name) = 'cod_collections'
                    ORDER BY index_name
                    """);

            assertThat(sellersConstraintsAfter).containsExactlyElementsOf(snapshotHolder.sellersConstraintsBefore);
            assertThat(sellersIndexesAfter).containsExactlyElementsOf(snapshotHolder.sellersIndexesBefore);
            assertThat(kycConstraintsAfter).containsExactlyElementsOf(snapshotHolder.kycConstraintsBefore);
            assertThat(kycIndexesAfter).containsExactlyElementsOf(snapshotHolder.kycIndexesBefore);
            assertThat(productsConstraintsAfter).containsExactlyElementsOf(snapshotHolder.productsConstraintsBefore);
            assertThat(productsIndexesAfter).containsExactlyElementsOf(snapshotHolder.productsIndexesBefore);
            assertThat(sellerOrdersConstraintsAfter).containsExactlyElementsOf(snapshotHolder.sellerOrdersConstraintsBefore);
            assertThat(sellerOrdersIndexesAfter).containsExactlyElementsOf(snapshotHolder.sellerOrdersIndexesBefore);
            assertThat(orderItemsConstraintsAfter).containsExactlyElementsOf(snapshotHolder.orderItemsConstraintsBefore);
            assertThat(orderItemsIndexesAfter).containsExactlyElementsOf(snapshotHolder.orderItemsIndexesBefore);
            assertThat(paymentsConstraintsAfter).containsExactlyElementsOf(snapshotHolder.paymentsConstraintsBefore);
            assertThat(paymentsIndexesAfter).containsExactlyElementsOf(snapshotHolder.paymentsIndexesBefore);
            assertThat(webhookEventsConstraintsAfter).containsExactlyElementsOf(snapshotHolder.webhookEventsConstraintsBefore);
            assertThat(webhookEventsIndexesAfter).containsExactlyElementsOf(snapshotHolder.webhookEventsIndexesBefore);
            assertThat(codCollectionsConstraintsAfter).containsExactlyElementsOf(snapshotHolder.codCollectionsConstraintsBefore);
            assertThat(codCollectionsIndexesAfter).containsExactlyElementsOf(snapshotHolder.codCollectionsIndexesBefore);
        }
    }

    @TestConfiguration
    static class SnapshotFlywayConfig {

        @Bean
        SchemaSnapshotHolder schemaSnapshotHolder() {
            return new SchemaSnapshotHolder();
        }

        @Bean
        FlywayMigrationStrategy snapshotFlywayMigrationStrategy(
                DataSource dataSource,
                SchemaSnapshotHolder holder
        ) {
            return flyway -> {
                flyway.migrate();
                try (Connection conn = dataSource.getConnection()) {
                    holder.sellersConstraintsBefore.addAll(querySingleColumn(conn, """
                            SELECT constraint_name FROM information_schema.table_constraints
                            WHERE LOWER(table_name) = 'sellers'
                            ORDER BY constraint_name
                            """));
                    holder.sellersIndexesBefore.addAll(querySingleColumn(conn, """
                            SELECT index_name FROM information_schema.indexes
                            WHERE LOWER(table_name) = 'sellers'
                            ORDER BY index_name
                            """));
                    holder.kycConstraintsBefore.addAll(querySingleColumn(conn, """
                            SELECT constraint_name FROM information_schema.table_constraints
                            WHERE LOWER(table_name) = 'seller_kyc_documents'
                            ORDER BY constraint_name
                            """));
                    holder.kycIndexesBefore.addAll(querySingleColumn(conn, """
                            SELECT index_name FROM information_schema.indexes
                            WHERE LOWER(table_name) = 'seller_kyc_documents'
                            ORDER BY index_name
                            """));
                    holder.productsConstraintsBefore.addAll(querySingleColumn(conn, """
                            SELECT constraint_name FROM information_schema.table_constraints
                            WHERE LOWER(table_name) = 'products'
                            ORDER BY constraint_name
                            """));
                    holder.productsIndexesBefore.addAll(querySingleColumn(conn, """
                            SELECT index_name FROM information_schema.indexes
                            WHERE LOWER(table_name) = 'products'
                            ORDER BY index_name
                            """));
                    holder.sellerOrdersConstraintsBefore.addAll(querySingleColumn(conn, """
                            SELECT constraint_name FROM information_schema.table_constraints
                            WHERE LOWER(table_name) = 'seller_orders'
                            ORDER BY constraint_name
                            """));
                    holder.sellerOrdersIndexesBefore.addAll(querySingleColumn(conn, """
                            SELECT index_name FROM information_schema.indexes
                            WHERE LOWER(table_name) = 'seller_orders'
                            ORDER BY index_name
                            """));
                    holder.orderItemsConstraintsBefore.addAll(querySingleColumn(conn, """
                            SELECT constraint_name FROM information_schema.table_constraints
                            WHERE LOWER(table_name) = 'order_items'
                            ORDER BY constraint_name
                            """));
                    holder.orderItemsIndexesBefore.addAll(querySingleColumn(conn, """
                            SELECT index_name FROM information_schema.indexes
                            WHERE LOWER(table_name) = 'order_items'
                            ORDER BY index_name
                            """));
                    holder.paymentsConstraintsBefore.addAll(querySingleColumn(conn, """
                            SELECT constraint_name FROM information_schema.table_constraints
                            WHERE LOWER(table_name) = 'payments'
                            ORDER BY constraint_name
                            """));
                    holder.paymentsIndexesBefore.addAll(querySingleColumn(conn, """
                            SELECT index_name FROM information_schema.indexes
                            WHERE LOWER(table_name) = 'payments'
                            ORDER BY index_name
                            """));
                    holder.webhookEventsConstraintsBefore.addAll(querySingleColumn(conn, """
                            SELECT constraint_name FROM information_schema.table_constraints
                            WHERE LOWER(table_name) = 'payment_webhook_events'
                            ORDER BY constraint_name
                            """));
                    holder.webhookEventsIndexesBefore.addAll(querySingleColumn(conn, """
                            SELECT index_name FROM information_schema.indexes
                            WHERE LOWER(table_name) = 'payment_webhook_events'
                            ORDER BY index_name
                            """));
                    holder.codCollectionsConstraintsBefore.addAll(querySingleColumn(conn, """
                            SELECT constraint_name FROM information_schema.table_constraints
                            WHERE LOWER(table_name) = 'cod_collections'
                            ORDER BY constraint_name
                            """));
                    holder.codCollectionsIndexesBefore.addAll(querySingleColumn(conn, """
                            SELECT index_name FROM information_schema.indexes
                            WHERE LOWER(table_name) = 'cod_collections'
                            ORDER BY index_name
                            """));
                } catch (Exception ex) {
                    throw new IllegalStateException("Failed to snapshot schema metadata after Flyway migration", ex);
                }
            };
        }
    }

    static class SchemaSnapshotHolder {
        final List<String> sellersConstraintsBefore = new CopyOnWriteArrayList<>();
        final List<String> sellersIndexesBefore = new CopyOnWriteArrayList<>();
        final List<String> kycConstraintsBefore = new CopyOnWriteArrayList<>();
        final List<String> kycIndexesBefore = new CopyOnWriteArrayList<>();
        final List<String> productsConstraintsBefore = new CopyOnWriteArrayList<>();
        final List<String> productsIndexesBefore = new CopyOnWriteArrayList<>();
        final List<String> sellerOrdersConstraintsBefore = new CopyOnWriteArrayList<>();
        final List<String> sellerOrdersIndexesBefore = new CopyOnWriteArrayList<>();
        final List<String> orderItemsConstraintsBefore = new CopyOnWriteArrayList<>();
        final List<String> orderItemsIndexesBefore = new CopyOnWriteArrayList<>();
        final List<String> paymentsConstraintsBefore = new CopyOnWriteArrayList<>();
        final List<String> paymentsIndexesBefore = new CopyOnWriteArrayList<>();
        final List<String> webhookEventsConstraintsBefore = new CopyOnWriteArrayList<>();
        final List<String> webhookEventsIndexesBefore = new CopyOnWriteArrayList<>();
        final List<String> codCollectionsConstraintsBefore = new CopyOnWriteArrayList<>();
        final List<String> codCollectionsIndexesBefore = new CopyOnWriteArrayList<>();
    }

    private static List<String> querySingleColumn(Connection conn, String sql) throws Exception {
        List<String> values = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                values.add(rs.getString(1));
            }
        }
        return values;
    }
}
