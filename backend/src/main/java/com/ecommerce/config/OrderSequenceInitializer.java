package com.ecommerce.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Ensures the PostgreSQL sequence used for concurrency-safe order numbers exists on startup.
 */
@Component
@ConditionalOnProperty(name = "app.orders.sequence-init", havingValue = "true", matchIfMissing = true)
public class OrderSequenceInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(OrderSequenceInitializer.class);

    private final JdbcTemplate jdbcTemplate;

    public OrderSequenceInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(String... args) {
        jdbcTemplate.execute("ALTER TABLE users ADD COLUMN IF NOT EXISTS token_version BIGINT NOT NULL DEFAULT 0");
        jdbcTemplate.execute("CREATE SEQUENCE IF NOT EXISTS order_number_seq START WITH 1 INCREMENT BY 1");
        jdbcTemplate.execute("ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_status_check");
        jdbcTemplate.execute(
                "ALTER TABLE orders ADD CONSTRAINT orders_status_check "
                        + "CHECK (status IN ('PENDING_PAYMENT', 'PLACED', 'CONFIRMED', 'PROCESSING', 'SHIPPED', 'DELIVERED', 'CANCELLED'))"
        );
        jdbcTemplate.execute("ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_payment_status_check");
        jdbcTemplate.execute(
                "ALTER TABLE orders ADD CONSTRAINT orders_payment_status_check "
                        + "CHECK (payment_status IS NULL OR payment_status IN ('PENDING', 'UNPAID', 'PAID', 'FAILED', 'CANCELLED'))"
        );
        jdbcTemplate.execute("ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_payment_method_check");
        jdbcTemplate.execute(
                "ALTER TABLE orders ADD CONSTRAINT orders_payment_method_check "
                        + "CHECK (payment_method IS NULL OR payment_method IN ('COD', 'RAZORPAY'))"
        );
        jdbcTemplate.execute("ALTER TABLE payments ALTER COLUMN razorpay_order_id DROP NOT NULL");
        jdbcTemplate.execute("ALTER TABLE payments DROP CONSTRAINT IF EXISTS payments_status_check");
        jdbcTemplate.execute(
                "ALTER TABLE payments ADD CONSTRAINT payments_status_check "
                        + "CHECK (status IN ('PENDING', 'UNPAID', 'PAID', 'FAILED', 'CANCELLED'))"
        );
        jdbcTemplate.execute("ALTER TABLE payments DROP CONSTRAINT IF EXISTS payments_payment_method_check");
        jdbcTemplate.execute(
                "ALTER TABLE payments ADD CONSTRAINT payments_payment_method_check "
                        + "CHECK (payment_method IS NULL OR payment_method IN ('COD', 'RAZORPAY'))"
        );
        log.debug("Verified PostgreSQL users.token_version, order_number_seq, and order/payment constraints.");
    }
}
