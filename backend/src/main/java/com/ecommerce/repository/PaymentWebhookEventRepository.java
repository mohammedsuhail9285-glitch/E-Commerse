package com.ecommerce.repository;

import com.ecommerce.entity.PaymentWebhookEvent;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for recorded Razorpay webhook event deliveries.
 */
public interface PaymentWebhookEventRepository extends JpaRepository<PaymentWebhookEvent, Long> {

    boolean existsByEventId(String eventId);

    Optional<PaymentWebhookEvent> findByEventId(String eventId);
}
