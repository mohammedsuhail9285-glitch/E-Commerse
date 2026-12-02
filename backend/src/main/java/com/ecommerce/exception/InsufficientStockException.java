package com.ecommerce.exception;

/**
 * Thrown when requested order item quantities exceed available product stock.
 */
public class InsufficientStockException extends RuntimeException {

    public InsufficientStockException(String message) {
        super(message);
    }
}
