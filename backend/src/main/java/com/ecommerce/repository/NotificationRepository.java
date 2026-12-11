package com.ecommerce.repository;

import com.ecommerce.entity.Notification;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByRecipientIdOrderByCreatedAtDesc(Long recipientId, Pageable pageable);

    long countByRecipientIdAndReadAtIsNull(Long recipientId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Notification> findByIdAndRecipientId(Long id, Long recipientId);

    @Modifying
    @Query("""
            UPDATE Notification notification
            SET notification.readAt = :readAt
            WHERE notification.recipient.id = :recipientId
              AND notification.readAt IS NULL
            """)
    int markAllRead(@Param("recipientId") Long recipientId, @Param("readAt") Instant readAt);

    @Modifying
    @Query(value = """
            INSERT INTO notifications (
                recipient_user_id, event_key, category, title, message, target_url, created_at
            )
            SELECT :recipientId, :eventKey, :category, :title, :message, :targetUrl, CURRENT_TIMESTAMP
            WHERE NOT EXISTS (
                SELECT 1 FROM notifications existing
                WHERE existing.recipient_user_id = :recipientId
                  AND existing.event_key = :eventKey
            )
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("recipientId") Long recipientId,
            @Param("eventKey") String eventKey,
            @Param("category") String category,
            @Param("title") String title,
            @Param("message") String message,
            @Param("targetUrl") String targetUrl
    );
}
