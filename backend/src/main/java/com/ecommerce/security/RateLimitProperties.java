package com.ecommerce.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Externalized configuration properties for bounded in-memory request rate limiting.
 */
@Component
public class RateLimitProperties {

    private final boolean enabled;
    private final int windowSeconds;
    private final int maxBuckets;
    private final int loginMaxRequests;
    private final int registerMaxRequests;
    private final int orderLookupMaxRequests;
    private final int checkoutPaymentMaxRequests;
    private final int passwordChangeMaxRequests;
    private final int kycUploadMaxRequests;
    private final int productImageUploadMaxRequests;

    public RateLimitProperties(
            boolean enabled,
            int windowSeconds,
            int maxBuckets,
            int loginMaxRequests,
            int registerMaxRequests,
            int orderLookupMaxRequests,
            int checkoutPaymentMaxRequests
    ) {
        this(
                enabled,
                windowSeconds,
                maxBuckets,
                loginMaxRequests,
                registerMaxRequests,
                orderLookupMaxRequests,
                checkoutPaymentMaxRequests,
                5,
                10,
                20
        );
    }

    public RateLimitProperties(
            boolean enabled,
            int windowSeconds,
            int maxBuckets,
            int loginMaxRequests,
            int registerMaxRequests,
            int orderLookupMaxRequests,
            int checkoutPaymentMaxRequests,
            int passwordChangeMaxRequests
    ) {
        this(
                enabled,
                windowSeconds,
                maxBuckets,
                loginMaxRequests,
                registerMaxRequests,
                orderLookupMaxRequests,
                checkoutPaymentMaxRequests,
                passwordChangeMaxRequests,
                10,
                20
        );
    }

    public RateLimitProperties(
            boolean enabled,
            int windowSeconds,
            int maxBuckets,
            int loginMaxRequests,
            int registerMaxRequests,
            int orderLookupMaxRequests,
            int checkoutPaymentMaxRequests,
            int passwordChangeMaxRequests,
            int kycUploadMaxRequests
    ) {
        this(
                enabled,
                windowSeconds,
                maxBuckets,
                loginMaxRequests,
                registerMaxRequests,
                orderLookupMaxRequests,
                checkoutPaymentMaxRequests,
                passwordChangeMaxRequests,
                kycUploadMaxRequests,
                20
        );
    }

    @Autowired
    public RateLimitProperties(
            @Value("${app.security.rate-limit.enabled:true}") boolean enabled,
            @Value("${app.security.rate-limit.window-seconds:60}") int windowSeconds,
            @Value("${app.security.rate-limit.max-buckets:10000}") int maxBuckets,
            @Value("${app.security.rate-limit.login-max-requests:10}") int loginMaxRequests,
            @Value("${app.security.rate-limit.register-max-requests:5}") int registerMaxRequests,
            @Value("${app.security.rate-limit.order-lookup-max-requests:15}") int orderLookupMaxRequests,
            @Value("${app.security.rate-limit.checkout-payment-max-requests:15}") int checkoutPaymentMaxRequests,
            @Value("${app.security.rate-limit.password-change-max-requests:5}") int passwordChangeMaxRequests,
            @Value("${app.security.rate-limit.kyc-upload-max-requests:10}") int kycUploadMaxRequests,
            @Value("${app.security.rate-limit.product-image-upload-max-requests:20}") int productImageUploadMaxRequests
    ) {
        this.enabled = enabled;
        this.windowSeconds = Math.max(1, windowSeconds);
        this.maxBuckets = Math.max(100, maxBuckets);
        this.loginMaxRequests = Math.max(1, loginMaxRequests);
        this.registerMaxRequests = Math.max(1, registerMaxRequests);
        this.orderLookupMaxRequests = Math.max(1, orderLookupMaxRequests);
        this.checkoutPaymentMaxRequests = Math.max(1, checkoutPaymentMaxRequests);
        this.passwordChangeMaxRequests = Math.max(1, passwordChangeMaxRequests);
        this.kycUploadMaxRequests = Math.max(1, kycUploadMaxRequests);
        this.productImageUploadMaxRequests = Math.max(1, productImageUploadMaxRequests);
    }

    public static RateLimitProperties defaults() {
        return new RateLimitProperties(true, 60, 10000, 10, 5, 15, 15, 5, 10, 20);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getWindowSeconds() {
        return windowSeconds;
    }

    public int getMaxBuckets() {
        return maxBuckets;
    }

    public int getLoginMaxRequests() {
        return loginMaxRequests;
    }

    public int getRegisterMaxRequests() {
        return registerMaxRequests;
    }

    public int getOrderLookupMaxRequests() {
        return orderLookupMaxRequests;
    }

    public int getCheckoutPaymentMaxRequests() {
        return checkoutPaymentMaxRequests;
    }

    public int getPasswordChangeMaxRequests() {
        return passwordChangeMaxRequests;
    }

    public int getKycUploadMaxRequests() {
        return kycUploadMaxRequests;
    }

    public int getProductImageUploadMaxRequests() {
        return productImageUploadMaxRequests;
    }
}
