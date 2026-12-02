package com.ecommerce.exception;

/**
 * Thrown when request query parameters or inputs fail business validation rules.
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
