package com.ecommerce.dto;

import com.ecommerce.entity.NotificationCategory;
import java.time.Instant;

public record NotificationResponse(
        Long id,
        NotificationCategory category,
        String title,
        String message,
        String targetUrl,
        Instant createdAt,
        Instant readAt,
        boolean unread
) {
}
