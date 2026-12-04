package com.ecommerce.exception;

/**
 * Thrown when communicating with the external Razorpay payment gateway fails or returns an upstream error.
 */
public class PaymentGatewayException extends RuntimeException {

    public PaymentGatewayException(String message) {
        super(message);
    }

    public PaymentGatewayException(String message, Throwable cause) {
        super(message, cause);
    }
}
