package com.ecommerce.exception;

/**
 * Thrown when an operation cannot proceed because a resource is referenced by existing records.
 */
public class ResourceInUseException extends RuntimeException {

    public ResourceInUseException(String message) {
        super(message);
    }

    public ResourceInUseException(String message, Throwable cause) {
        super(message, cause);
    }
}
