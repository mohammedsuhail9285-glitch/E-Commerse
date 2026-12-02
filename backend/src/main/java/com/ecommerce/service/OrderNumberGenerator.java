package com.ecommerce.service;

import java.time.Year;
import java.time.ZoneId;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Generates unique, concurrency-safe customer order numbers backed by the PostgreSQL
 * {@code order_number_seq} sequence (e.g., {@code SHOP-2026-000001}).
 */
@Service
public class OrderNumberGenerator {

    private static final ZoneId STORE_ZONE = ZoneId.of("Asia/Kolkata");

    private final JdbcTemplate jdbcTemplate;

    public OrderNumberGenerator(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Fetches the next sequence value atomically from PostgreSQL and formats the order reference.
     */
    public String nextOrderNumber() {
        Long seqValue = jdbcTemplate.queryForObject("SELECT nextval('order_number_seq')", Long.class);
        if (seqValue == null) {
            throw new IllegalStateException("Failed to obtain next sequence value for order number.");
        }
        int year = Year.now(STORE_ZONE).getValue();
        return String.format("SHOP-%d-%06d", year, seqValue);
    }
}
