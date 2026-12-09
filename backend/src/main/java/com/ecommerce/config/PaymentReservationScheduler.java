package com.ecommerce.config;

import com.ecommerce.service.PaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Periodically releases stock reserved by expired PENDING_PAYMENT orders.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.payments.expiration-job-enabled", havingValue = "true", matchIfMissing = true)
public class PaymentReservationScheduler {

    private static final Logger log = LoggerFactory.getLogger(PaymentReservationScheduler.class);

    private final PaymentService paymentService;

    public PaymentReservationScheduler(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @Scheduled(fixedDelayString = "${app.payments.expiration-job-interval-ms:60000}")
    public void cleanupExpiredPendingPayments() {
        int released = paymentService.releaseExpiredPendingOrders();
        if (released > 0) {
            log.info("Released inventory for {} expired unpaid orders.", released);
        }
    }
}
