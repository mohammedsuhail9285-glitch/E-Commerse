package com.ecommerce.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Ensures the PostgreSQL order-number sequence and performance indexes exist on startup.
 * Flyway remains the source of truth for database constraints.
 */
@Component
@ConditionalOnProperty(name = "app.orders.sequence-init", havingValue = "true", matchIfMissing = true)
public class OrderSequenceInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(OrderSequenceInitializer.class);

    private static final String SCHEMA_CHECK_SQL = """
            SELECT
                EXISTS (
                    SELECT 1 FROM information_schema.columns
                    WHERE table_schema = current_schema()
                      AND table_name = 'users'
                      AND column_name = 'token_version'
                )
                AND EXISTS (
                    SELECT 1 FROM pg_class c
                    JOIN pg_namespace n ON n.oid = c.relnamespace
                    WHERE n.nspname = current_schema()
                      AND c.relkind = 'S'
                      AND c.relname = 'order_number_seq'
                )
                AND (
                    SELECT COUNT(*) FROM pg_indexes
                    WHERE schemaname = current_schema()
                      AND indexname IN (
                          'idx_users_email_lower',
                          'idx_products_category_lower',
                          'idx_products_active_created_id',
                          'idx_orders_status_expires',
                          'idx_orders_payment_status',
                          'idx_orders_payment_method',
                          'idx_orders_user_created'
                      )
                ) = 7
            """;

    private final JdbcTemplate jdbcTemplate;

    public OrderSequenceInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(String... args) {
        if (isSchemaUpToDate()) {
            log.debug("PostgreSQL sequence and performance indexes already present; skipping startup DDL.");
            return;
        }

        jdbcTemplate.execute("ALTER TABLE users ADD COLUMN IF NOT EXISTS token_version BIGINT NOT NULL DEFAULT 0");
        jdbcTemplate.execute("CREATE SEQUENCE IF NOT EXISTS order_number_seq START WITH 1 INCREMENT BY 1");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_users_email_lower ON users (LOWER(email))");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_products_category_lower ON products (LOWER(category))");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_products_active_created_id ON products (active, created_at DESC, id ASC)");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_orders_status_expires ON orders (status, payment_expires_at)");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_orders_payment_status ON orders (payment_status)");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_orders_payment_method ON orders (payment_method)");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_orders_user_created ON orders (user_id, created_at DESC)");
        log.debug("Verified PostgreSQL users.token_version, order_number_seq, and performance indexes.");
    }

    private boolean isSchemaUpToDate() {
        try {
            Boolean ready = jdbcTemplate.query(
                    SCHEMA_CHECK_SQL,
                    rs -> rs.next() ? rs.getBoolean(1) : Boolean.FALSE
            );
            return Boolean.TRUE.equals(ready);
        } catch (DataAccessException ex) {
            return false;
        }
    }
}
