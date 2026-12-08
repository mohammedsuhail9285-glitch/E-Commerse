package com.ecommerce.exception;

import org.springframework.http.HttpStatus;

/**
 * Raised when cloud image storage is unconfigured or an upstream asset operation fails.
 */
public class ImageStorageException extends RuntimeException {

    private final HttpStatus status;

    public ImageStorageException(String message) {
        this(message, HttpStatus.BAD_GATEWAY, null);
    }

    public ImageStorageException(String message, HttpStatus status) {
        this(message, status, null);
    }

    public ImageStorageException(String message, HttpStatus status, Throwable cause) {
        super(message, cause);
        this.status = status == null ? HttpStatus.BAD_GATEWAY : status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
