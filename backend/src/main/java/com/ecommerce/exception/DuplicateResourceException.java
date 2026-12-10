package com.ecommerce.exception;

/**
 * Thrown when creating or updating a resource violates a uniqueness rule (e.g. duplicate SKU).
 */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }

    public DuplicateResourceException(String message, Throwable cause) {
        super(message, cause);
    }
}
