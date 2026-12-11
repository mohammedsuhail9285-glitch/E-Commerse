package com.ecommerce.service;

import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.ProductRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Isolated REQUIRES_NEW persistence helpers so invalid-signature failures and expired
 * pending reservations commit reliably even when caller transactions roll back.
 */
@Service
public class PaymentAuditService {

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final ProductRepository productRepository;
    private final NotificationService notifications;

    public PaymentAuditService(
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            ProductRepository productRepository
    ) {
        this(orderRepository, paymentRepository, productRepository, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public PaymentAuditService(
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            ProductRepository productRepository,
            NotificationService notifications
    ) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.productRepository = productRepository;
        this.notifications = notifications;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordVerificationFailure(
            String orderNumber,
            String razorpayOrderId,
            String razorpayPaymentId,
            String failureCode,
            String failureReason
    ) {
        Order lockedOrder = orderRepository.findByOrderNumberForUpdate(orderNumber).orElse(null);
        if (lockedOrder == null || lockedOrder.getPaymentStatus() == PaymentStatus.PAID) {
            return;
        }
        lockedOrder.setPaymentStatus(PaymentStatus.FAILED);
        Order failedOrder = orderRepository.save(lockedOrder);
        if (notifications != null) {
            notifications.paymentChanged(failedOrder, PaymentStatus.FAILED);
        }

        Payment payment = paymentRepository.findByRazorpayOrderId(razorpayOrderId).orElse(null);
        if (payment != null && payment.getOrder().getId().equals(lockedOrder.getId())) {
            if (razorpayPaymentId != null && !razorpayPaymentId.isBlank()) {
                payment.setRazorpayPaymentId(razorpayPaymentId.trim());
            }
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureCode(failureCode);
            payment.setFailureReason(failureReason);
            paymentRepository.save(payment);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void cancelExpiredOrderIfNeeded(String orderNumber) {
        Order lockedOrder = orderRepository.findByOrderNumberForUpdate(orderNumber).orElse(null);
        if (lockedOrder == null
                || lockedOrder.getStatus() != OrderStatus.PENDING_PAYMENT
                || lockedOrder.getPaymentStatus() == PaymentStatus.PAID) {
            return;
        }
        Instant expiresAt = lockedOrder.getPaymentExpiresAt();
        if (expiresAt != null && expiresAt.isBefore(Instant.now())) {
            restoreInventoryAndCancelOrder(lockedOrder, "Payment window expired");
        }
    }

    /**
     * Releases reserved inventory exactly once when transitioning from PENDING_PAYMENT to CANCELLED,
     * updating child seller shipments in lockstep.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void restoreInventoryAndCancelOrder(Order lockedOrder, String reason) {
        if (lockedOrder.getStatus() != OrderStatus.PENDING_PAYMENT
                || lockedOrder.getPaymentStatus() == PaymentStatus.PAID) {
            return;
        }

        restoreInventoryForOrder(lockedOrder);

        Instant now = Instant.now();
        Hibernate.initialize(lockedOrder.getSellerOrders());
        for (SellerOrder subOrder : lockedOrder.getSellerOrders()) {
            if (subOrder.getStatus() != OrderStatus.CANCELLED) {
                OrderStatus previousStatus = subOrder.getStatus();
                OrderFulfillmentSupport.applySubOrderTransition(
                        subOrder,
                        OrderStatus.CANCELLED,
                        null,
                        null,
                        reason,
                        now
                );
                if (notifications != null) {
                    notifications.shipmentChanged(subOrder, previousStatus, OrderStatus.CANCELLED);
                }
            }
        }

        lockedOrder.setStatus(OrderStatus.CANCELLED);
        lockedOrder.setPaymentStatus(PaymentStatus.CANCELLED);
        lockedOrder.setPaymentExpiresAt(null);
        Order cancelledOrder = orderRepository.save(lockedOrder);
        if (notifications != null) {
            notifications.paymentChanged(cancelledOrder, PaymentStatus.CANCELLED);
        }

        List<Payment> payments = paymentRepository.findByOrderIdOrderByCreatedAtDesc(lockedOrder.getId());
        for (Payment payment : payments) {
            if (payment.getStatus() == PaymentStatus.PENDING) {
                payment.setStatus(PaymentStatus.CANCELLED);
                payment.setFailureCode("CANCELLED");
                payment.setFailureReason(reason);
            }
        }
        if (!payments.isEmpty()) {
            paymentRepository.saveAll(payments);
        }
    }

    /**
     * Locks product rows in ascending ID order and restores each order item's quantity once.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void restoreInventoryForOrder(Order lockedOrder) {
        restoreQuantities(lockedOrder.getItems());
    }

    /**
     * Locks product rows in ascending ID order and restores inventory strictly for one seller shipment.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void restoreInventoryForSellerOrder(SellerOrder subOrder) {
        if (subOrder == null) {
            return;
        }
        restoreQuantities(subOrder.getItems());
    }

    private void restoreQuantities(List<OrderItem> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        Map<Long, Integer> restoreQuantities = new TreeMap<>();
        for (OrderItem item : items) {
            if (item.getProduct() != null && item.getProduct().getId() != null) {
                restoreQuantities.merge(item.getProduct().getId(), item.getQuantity(), Integer::sum);
            }
        }

        if (restoreQuantities.isEmpty()) {
            return;
        }

        List<Long> sortedIds = List.copyOf(restoreQuantities.keySet());
        List<Product> lockedProducts = productRepository.findAllByIdInForUpdate(sortedIds);
        Map<Long, Product> productMap = lockedProducts.stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        for (Long productId : sortedIds) {
            Product product = productMap.get(productId);
            if (product != null) {
                int current = product.getStockQuantity() == null ? 0 : product.getStockQuantity();
                product.setStockQuantity(current + restoreQuantities.get(productId));
            }
        }
        productRepository.saveAll(lockedProducts);
    }
}
