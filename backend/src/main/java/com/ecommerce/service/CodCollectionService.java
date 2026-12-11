package com.ecommerce.service;

import com.ecommerce.entity.CodCollection;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.CodCollectionRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.hibernate.Hibernate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records immutable admin-audited COD collections and maintains the parent COD payment state.
 */
@Service
@Transactional(readOnly = true)
public class CodCollectionService {

    private final OrderRepository orderRepository;
    private final CodCollectionRepository codCollectionRepository;
    private final PaymentRepository paymentRepository;
    private final NotificationService notifications;

    public CodCollectionService(
            OrderRepository orderRepository,
            CodCollectionRepository codCollectionRepository,
            PaymentRepository paymentRepository
    ) {
        this(orderRepository, codCollectionRepository, paymentRepository, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public CodCollectionService(
            OrderRepository orderRepository,
            CodCollectionRepository codCollectionRepository,
            PaymentRepository paymentRepository,
            NotificationService notifications
    ) {
        this.orderRepository = orderRepository;
        this.codCollectionRepository = codCollectionRepository;
        this.paymentRepository = paymentRepository;
        this.notifications = notifications;
    }

    @Transactional
    public CodCollection recordCollection(
            String orderNumber,
            String subOrderNumber,
            BigDecimal amount,
            User authenticatedAdmin
    ) {
        if (authenticatedAdmin == null || authenticatedAdmin.getRole() != Role.ADMIN) {
            throw new ForbiddenOperationException("Only an authenticated administrator can record COD collection.");
        }
        if (amount == null || amount.signum() <= 0 || amount.scale() > 2) {
            throw new BadRequestException("Collection amount must be a positive INR amount with at most two decimals.");
        }

        Order parent = orderRepository.findByOrderNumberForUpdate(normalize(orderNumber))
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));
        if (parent.getPaymentMethod() != PaymentMethod.COD) {
            throw new BadRequestException("COD collection can only be recorded for Cash on Delivery orders.");
        }
        if (parent.getPaymentStatus() == PaymentStatus.PAID) {
            throw new DuplicateResourceException("This COD order is already fully paid.");
        }

        Hibernate.initialize(parent.getSellerOrders());
        SellerOrder shipment = parent.getSellerOrders().stream()
                .filter(candidate -> candidate.getSubOrderNumber().equalsIgnoreCase(normalize(subOrderNumber)))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Seller shipment not found inside this order."));
        Hibernate.initialize(shipment.getCodCollection());

        if (shipment.getStatus() != OrderStatus.SHIPPED && shipment.getStatus() != OrderStatus.DELIVERED) {
            throw new BadRequestException("COD collection can only be recorded for a shipped or delivered shipment.");
        }
        if (shipment.getCodCollection() != null
                || codCollectionRepository.existsBySellerOrderId(shipment.getId())) {
            throw new DuplicateResourceException("COD collection has already been recorded for this shipment.");
        }

        // Checkout currently has no shipping, tax, or discount adjustments: each shipment's
        // payable amount is its persisted line subtotal (not its commission or seller net amount).
        BigDecimal payableAmount = shipment.getSubtotalAmount();
        if (payableAmount == null || payableAmount.compareTo(amount) != 0) {
            throw new BadRequestException("Collection amount must exactly match the shipment payable amount of INR "
                    + (payableAmount != null ? payableAmount : BigDecimal.ZERO) + ".");
        }

        CodCollection collection = new CodCollection(shipment, amount, Instant.now(), authenticatedAdmin);
        try {
            codCollectionRepository.saveAndFlush(collection);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("COD collection has already been recorded for this shipment.");
        }
        shipment.setCodCollection(collection);

        recalculateParentPaymentStatus(parent);
        orderRepository.save(parent);
        return collection;
    }

    /** Prevents cancellations that would require a COD refund, which is not supported here. */
    public void ensureNotCollected(SellerOrder shipment) {
        if (shipment != null && (shipment.getCodCollection() != null
                || (shipment.getId() != null && codCollectionRepository.existsBySellerOrderId(shipment.getId())))) {
            throw new BadRequestException("A COD shipment with recorded cash collection cannot be cancelled without a refund process.");
        }
    }

    /**
     * Recomputes the COD parent state after an unpaid shipment is cancelled. Cancelled shipments
     * without a collection are no longer required; any already collected shipment remains in the
     * accounting set and is never silently refunded.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recalculateParentPaymentStatus(Order parent) {
        if (parent == null || parent.getPaymentMethod() != PaymentMethod.COD) {
            return;
        }
        Hibernate.initialize(parent.getSellerOrders());
        List<SellerOrder> shipments = parent.getSellerOrders();
        long requiredCount = shipments.stream()
                .filter(shipment -> shipment.getStatus() != OrderStatus.CANCELLED || hasCollection(shipment))
                .count();
        long collectedCount = shipments.stream().filter(this::hasCollection).count();

        PaymentStatus targetStatus;
        if (collectedCount == 0) {
            targetStatus = PaymentStatus.UNPAID;
        } else if (requiredCount > 0 && collectedCount >= requiredCount) {
            targetStatus = PaymentStatus.PAID;
        } else {
            targetStatus = PaymentStatus.PARTIALLY_PAID;
        }

        PaymentStatus previousStatus = parent.getPaymentStatus();
        parent.setPaymentStatus(targetStatus);
        if (targetStatus == PaymentStatus.PAID && parent.getPaidAt() == null) {
            parent.setPaidAt(Instant.now());
        }

        Payment codPayment = paymentRepository.findByOrderIdOrderByCreatedAtDesc(parent.getId()).stream()
                .filter(payment -> payment.getPaymentMethod() == PaymentMethod.COD)
                .findFirst()
                .orElseGet(() -> createLegacyCodPayment(parent));
        codPayment.setStatus(targetStatus);
        paymentRepository.save(codPayment);
        if (notifications != null && previousStatus != targetStatus) {
            notifications.paymentChanged(parent, targetStatus);
        }
    }

    private boolean hasCollection(SellerOrder shipment) {
        Hibernate.initialize(shipment.getCodCollection());
        return shipment.getCodCollection() != null
                || (shipment.getId() != null && codCollectionRepository.existsBySellerOrderId(shipment.getId()));
    }

    private Payment createLegacyCodPayment(Order parent) {
        Payment payment = new Payment();
        payment.setOrder(parent);
        payment.setProvider("CASH_ON_DELIVERY");
        payment.setPaymentMethod(PaymentMethod.COD);
        payment.setAmountInr(parent.getTotalAmount());
        payment.setAmountPaise(parent.getTotalAmount().movePointRight(2).longValueExact());
        payment.setCurrency("INR");
        payment.setStatus(PaymentStatus.UNPAID);
        return payment;
    }

    private static String normalize(String value) {
        if (value == null || value.isBlank()) {
            throw new BadRequestException("Order and seller shipment numbers are required.");
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }
}
