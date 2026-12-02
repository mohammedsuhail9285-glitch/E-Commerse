package com.ecommerce.entity;

/**
 * Extensible lifecycle status values for customer orders.
 */
public enum OrderStatus {
    PLACED,
    CONFIRMED,
    PROCESSING,
    SHIPPED,
    DELIVERED,
    CANCELLED
}
