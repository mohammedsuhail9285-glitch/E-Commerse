package com.ecommerce.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.entity.Order;
import com.ecommerce.entity.User;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.NotificationRepository;
import com.ecommerce.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {
    @Mock NotificationRepository notifications;
    @Mock UserRepository users;
    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(notifications, users);
    }

    @Test
    void repeatedOrderEventsUseStableRecipientScopedIdempotencyKeys() {
        User customer = new User();
        customer.setId(11L);
        Order order = new Order();
        order.setId(25L);
        order.setOrderNumber("SS-25");
        order.setUser(customer);
        when(users.findIdsByRoleAndActiveTrue(com.ecommerce.entity.Role.ADMIN)).thenReturn(List.of(99L));

        service.orderPlaced(order);
        service.orderPlaced(order);

        verify(notifications, org.mockito.Mockito.times(2)).insertIfAbsent(
                eq(11L), eq("order:25:placed"), eq("ORDER"), eq("Order placed"),
                eq("Order SS-25 has been placed."), eq("/order-confirmation/SS-25"));
        verify(notifications, org.mockito.Mockito.times(2)).insertIfAbsent(
                eq(99L), eq("order:25:placed"), eq("ORDER"), eq("New customer order"),
                eq("Order SS-25 has been placed."), eq("/admin/orders"));
    }

    @Test
    void aRecipientCannotReadAnotherUsersNotification() {
        when(notifications.findByIdAndRecipientId(17L, 11L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.markRead(11L, 17L));
        verify(notifications, never()).markAllRead(eq(11L), org.mockito.ArgumentMatchers.any());
    }
}
