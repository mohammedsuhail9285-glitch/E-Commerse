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
        jdbcTemplate.execute("CREATE SEQUENCE IF NOT EXISTS order_number_seq START WITH 1 INCREMENT BY 1");
        log.debug("Verified PostgreSQL sequence order_number_seq.");
    }
}
