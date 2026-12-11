package com.ecommerce.controller;

import com.ecommerce.dto.NotificationResponse;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.UnreadNotificationCountResponse;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.NotificationService;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
@PreAuthorize("hasAnyRole('CUSTOMER', 'SELLER', 'ADMIN')")
public class NotificationController {

    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public PagedResponse<NotificationResponse> list(
            @AuthenticationPrincipal ShopSphereUserDetails principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return notifications.list(principal.getUserId(), page, size);
    }

    @GetMapping("/unread-count")
    public UnreadNotificationCountResponse unreadCount(
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return notifications.unreadCount(principal.getUserId());
    }

    @PatchMapping("/{notificationId}/read")
    public NotificationResponse markRead(
            @PathVariable Long notificationId,
            @AuthenticationPrincipal ShopSphereUserDetails principal
    ) {
        return notifications.markRead(principal.getUserId(), notificationId);
    }

    @PatchMapping("/read-all")
    public Map<String, Integer> markAllRead(@AuthenticationPrincipal ShopSphereUserDetails principal) {
        return Map.of("updatedCount", notifications.markAllRead(principal.getUserId()));
    }
}
