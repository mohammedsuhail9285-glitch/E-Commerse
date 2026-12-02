package com.ecommerce.exception;

/**
 * Thrown when an operation is disabled or requires authentication/authorization in a later phase.
 */
public class ForbiddenOperationException extends RuntimeException {

    public ForbiddenOperationException(String message) {
        super(message);
    }
}
