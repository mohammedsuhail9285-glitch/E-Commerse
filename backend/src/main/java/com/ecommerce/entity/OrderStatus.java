package com.ecommerce.entity;

/**
 * Lifecycle status values for customer orders.
 */
public enum OrderStatus {
    PENDING_PAYMENT,
    PLACED,
    CONFIRMED,
    PROCESSING,
    SHIPPED,
    DELIVERED,
    CANCELLED
}
