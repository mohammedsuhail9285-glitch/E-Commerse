package com.ecommerce.service;

import com.ecommerce.dto.NotificationResponse;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.UnreadNotificationCountResponse;
import com.ecommerce.entity.Notification;
import com.ecommerce.entity.NotificationCategory;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.ProductReview;
import com.ecommerce.entity.ProductReviewStatus;
import com.ecommerce.entity.Refund;
import com.ecommerce.entity.ReturnRequest;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.entity.User;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.NotificationRepository;
import com.ecommerce.repository.UserRepository;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class NotificationService {

    private static final int MAX_PAGE_SIZE = 50;

    private final NotificationRepository notifications;
    private final UserRepository users;

    public NotificationService(NotificationRepository notifications, UserRepository users) {
        this.notifications = notifications;
        this.users = users;
    }

    public PagedResponse<NotificationResponse> list(Long recipientId, int page, int size) {
        validatePage(page, size);
        return PagedResponse.from(notifications.findByRecipientIdOrderByCreatedAtDesc(
                recipientId, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))).map(this::response));
    }

    public UnreadNotificationCountResponse unreadCount(Long recipientId) {
        return new UnreadNotificationCountResponse(notifications.countByRecipientIdAndReadAtIsNull(recipientId));
    }

    @Transactional
    public NotificationResponse markRead(Long recipientId, Long notificationId) {
        Notification notification = notifications.findByIdAndRecipientId(notificationId, recipientId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found."));
        notification.markRead(Instant.now());
        return response(notification);
    }

    @Transactional
    public int markAllRead(Long recipientId) {
        return notifications.markAllRead(recipientId, Instant.now());
    }

    @Transactional
    public void orderPlaced(Order order) {
        if (order == null || order.getId() == null) {
            return;
        }
        String eventKey = "order:" + order.getId() + ":placed";
        String message = "Order " + order.getOrderNumber() + " has been placed.";
        if (order.getUser() != null) {
            create(order.getUser().getId(), eventKey, NotificationCategory.ORDER,
                    "Order placed", message, "/order-confirmation/" + order.getOrderNumber());
        }
        for (SellerOrder shipment : order.getSellerOrders()) {
            notifySeller(shipment.getSeller(), eventKey, NotificationCategory.ORDER,
                    "New customer order", "Shipment " + shipment.getSubOrderNumber() + " is ready to process.",
                    "/seller/orders/" + shipment.getSubOrderNumber());
        }
        notifyAdmins(eventKey, NotificationCategory.ORDER, "New customer order", message, "/admin/orders");
    }

    @Transactional
    public void paymentChanged(Order order, PaymentStatus status) {
        if (order == null || order.getId() == null || status == null) {
            return;
        }
        String eventKey = "order:" + order.getId() + ":payment:" + status.name();
        String message = status == PaymentStatus.PAID
                ? "Payment for order " + order.getOrderNumber() + " was confirmed."
                : "Payment for order " + order.getOrderNumber() + " needs attention: " + status.name() + ".";
        if (order.getUser() != null) {
            create(order.getUser().getId(), eventKey, NotificationCategory.PAYMENT,
                    status == PaymentStatus.PAID ? "Payment confirmed" : "Payment update", message,
                    "/order-confirmation/" + order.getOrderNumber());
        }
        if (status == PaymentStatus.PAID) {
            for (SellerOrder shipment : order.getSellerOrders()) {
                notifySeller(shipment.getSeller(), eventKey, NotificationCategory.PAYMENT,
                        "Order payment confirmed", "Shipment " + shipment.getSubOrderNumber() + " is ready to fulfill.",
                        "/seller/orders/" + shipment.getSubOrderNumber());
            }
        } else {
            notifyAdmins(eventKey, NotificationCategory.PAYMENT, "Payment needs attention",
                    message, "/admin/orders");
        }
    }

    @Transactional
    public void shipmentChanged(SellerOrder shipment, OrderStatus previous, OrderStatus current) {
        if (shipment == null || shipment.getId() == null || shipment.getParentOrder() == null || current == null) {
            return;
        }
        Order order = shipment.getParentOrder();
        String eventKey = "shipment:" + shipment.getId() + ":" + current.name();
        String message = "Shipment " + shipment.getSubOrderNumber() + " changed to "
                + current.name().toLowerCase().replace('_', ' ') + ".";
        if (order.getUser() != null) {
            create(order.getUser().getId(), eventKey, NotificationCategory.FULFILLMENT,
                    "Shipment update", message, "/order-confirmation/" + order.getOrderNumber());
        }
        if (previous != current && current == OrderStatus.DELIVERED) {
            notifySeller(shipment.getSeller(), eventKey, NotificationCategory.FULFILLMENT,
                    "Shipment delivered", message, "/seller/orders/" + shipment.getSubOrderNumber());
        }
    }

    @Transactional
    public void returnChanged(ReturnRequest request, String eventName) {
        if (request == null || request.getId() == null || eventName == null) {
            return;
        }
        String eventKey = "return:" + request.getId() + ":" + eventName;
        String message = "Return request #" + request.getId() + " was " + eventName.toLowerCase().replace('_', ' ') + ".";
        create(request.getCustomer().getId(), eventKey, NotificationCategory.RETURN,
                "Return request update", message, "/returns");
        notifySeller(request.getSellerOrder().getSeller(), eventKey, NotificationCategory.RETURN,
                "Return request update", message, "/seller/returns");
        notifyAdmins(eventKey, NotificationCategory.RETURN, "Return request update", message, "/admin/returns");
    }

    @Transactional
    public void refundChanged(Refund refund, String eventName) {
        if (refund == null || refund.getId() == null || eventName == null) {
            return;
        }
        ReturnRequest request = refund.getReturnRequest();
        String eventKey = "refund:" + refund.getId() + ":" + eventName;
        String message = "Refund for return #" + request.getId() + " was " + eventName.toLowerCase().replace('_', ' ') + ".";
        create(request.getCustomer().getId(), eventKey, NotificationCategory.REFUND,
                "Refund update", message, "/returns");
        notifySeller(request.getSellerOrder().getSeller(), eventKey, NotificationCategory.REFUND,
                "Refund update", message, "/seller/returns");
        notifyAdmins(eventKey, NotificationCategory.REFUND, "Refund update", message, "/admin/returns");
    }

    @Transactional
    public void reviewSubmitted(ProductReview review) {
        if (review == null || review.getId() == null) {
            return;
        }
        String eventKey = "review:" + review.getId() + ":submitted:" + review.getRevision();
        String message = "A verified purchaser submitted a review for " + review.getProduct().getName() + ".";
        notifySeller(review.getSeller(), eventKey, NotificationCategory.REVIEW,
                "New product review", message, "/seller/reviews");
        notifyAdmins(eventKey, NotificationCategory.REVIEW,
                "Product review awaiting moderation", message, "/admin/reviews");
    }

    @Transactional
    public void reviewModerated(ProductReview review, ProductReviewStatus status) {
        if (review == null || review.getId() == null || status == null) {
            return;
        }
        String eventKey = "review:" + review.getId() + ":moderated:" + review.getRevision();
        String message = "Your review for " + review.getProduct().getName() + " was " + status.name().toLowerCase() + ".";
        create(review.getCustomer().getId(), eventKey, NotificationCategory.REVIEW,
                "Review moderation update", message, "/reviews");
    }

    private void notifySeller(Seller seller, String eventKey, NotificationCategory category,
            String title, String message, String targetUrl) {
        if (seller != null && seller.getUser() != null) {
            create(seller.getUser().getId(), eventKey, category, title, message, targetUrl);
        }
    }

    private void notifyAdmins(String eventKey, NotificationCategory category,
            String title, String message, String targetUrl) {
        Set<Long> adminIds = new LinkedHashSet<>(users.findIdsByRoleAndActiveTrue(Role.ADMIN));
        for (Long adminId : adminIds) {
            create(adminId, eventKey, category, title, message, targetUrl);
        }
    }

    private void create(Long recipientId, String eventKey, NotificationCategory category,
            String title, String message, String targetUrl) {
        if (recipientId == null) {
            return;
        }
        notifications.insertIfAbsent(recipientId, eventKey, category.name(), title, message, targetUrl);
    }

    private NotificationResponse response(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getCategory(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getTargetUrl(),
                notification.getCreatedAt(),
                notification.getReadAt(),
                notification.getReadAt() == null
        );
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
    }
}
