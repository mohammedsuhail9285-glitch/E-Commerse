package com.ecommerce.entity;

/**
 * Payment verification lifecycle state tracked on orders and individual payment attempts.
 */
public enum PaymentStatus {
    PENDING,
    UNPAID,
    PARTIALLY_PAID,
    PAID,
    FAILED,
    CANCELLED
}
