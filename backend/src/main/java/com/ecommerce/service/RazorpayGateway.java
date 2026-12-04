package com.ecommerce.service;

/**
 * Abstraction over Razorpay SDK order creation and cryptographic signature verification,
 * enabling clean unit/controller testing with mocked responses.
 */
public interface RazorpayGateway {

    boolean isCheckoutConfigured();

    boolean isWebhookConfigured();

    String getPublicKeyId();

    String createOrder(long amountPaise, String currency, String receiptOrderNumber);

    boolean verifyPaymentSignature(String razorpayOrderId, String razorpayPaymentId, String razorpaySignature);

    boolean verifyWebhookSignature(String rawPayload, String signatureHeader);
}
