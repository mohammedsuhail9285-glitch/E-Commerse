package com.ecommerce.service;

import com.ecommerce.dto.AdminOrderDetailResponse;
import com.ecommerce.dto.AdminOrderSummaryResponse;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.UpdateOrderStatusRequest;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrative order querying, filtering, detail inspection, and strict lifecycle
 * state-machine transitions across parent orders and seller-specific sub-orders with
 * concurrency-safe stock restoration on cancellation.
 */
@Service
@Transactional(readOnly = true)
public class AdminOrderService {

    private static final int MAX_PAGE_SIZE = 50;

    private final OrderRepository orderRepository;
    private final PaymentAuditService paymentAuditService;
    private final PaymentRepository paymentRepository;
    private final CodCollectionService codCollectionService;
    private final NotificationService notifications;

    public AdminOrderService(OrderRepository orderRepository, PaymentAuditService paymentAuditService) {
        this(orderRepository, paymentAuditService, null, null, null);
    }

    public AdminOrderService(
            OrderRepository orderRepository,
            PaymentAuditService paymentAuditService,
            PaymentRepository paymentRepository
    ) {
        this(orderRepository, paymentAuditService, paymentRepository, null, null);
    }

    public AdminOrderService(
            OrderRepository orderRepository,
            PaymentAuditService paymentAuditService,
            PaymentRepository paymentRepository,
            CodCollectionService codCollectionService
    ) {
        this(orderRepository, paymentAuditService, paymentRepository, codCollectionService, null);
    }

    @Autowired
    public AdminOrderService(
            OrderRepository orderRepository,
            PaymentAuditService paymentAuditService,
            PaymentRepository paymentRepository,
            CodCollectionService codCollectionService,
            NotificationService notifications
    ) {
        this.orderRepository = orderRepository;
        this.paymentAuditService = paymentAuditService;
        this.paymentRepository = paymentRepository;
        this.codCollectionService = codCollectionService;
        this.notifications = notifications;
    }

    public PagedResponse<AdminOrderSummaryResponse> getOrders(
            String search,
            OrderStatus status,
            PaymentMethod paymentMethod,
            PaymentStatus paymentStatus,
            String sortDir,
            int page,
            int size
    ) {
        return getOrders(search, status, paymentMethod, paymentStatus, null, sortDir, page, size);
    }

    public PagedResponse<AdminOrderSummaryResponse> getOrders(
            String search,
            OrderStatus status,
            PaymentMethod paymentMethod,
            PaymentStatus paymentStatus,
            Long sellerId,
            String sortDir,
            int page,
            int size
    ) {
        if (page < 0) {
            throw new BadRequestException("Page index must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }

        Sort.Direction direction = parseSortDirection(sortDir);
        Sort sort = Sort.by(direction, "createdAt").and(Sort.by(direction, "id"));
        Pageable pageable = PageRequest.of(page, size, sort);

        Specification<Order> spec = buildOrderSpecification(
                search,
                status,
                paymentMethod,
                paymentStatus,
                sellerId
        );
        Page<AdminOrderSummaryResponse> mappedPage = orderRepository.findAll(spec, pageable)
                .map(order -> {
                    Hibernate.initialize(order.getSellerOrders());
                    return OrderMapper.toAdminSummaryResponse(order);
                });

        return PagedResponse.from(mappedPage);
    }

    public AdminOrderDetailResponse getOrderDetails(String orderNumber) {
        String normalized = normalizeOrderNumber(orderNumber);
        Order order = orderRepository.findByOrderNumberIgnoreCase(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));
        initializeOrderGraph(order);
        return buildAdminDetailResponse(order);
    }

    @Transactional
    public AdminOrderDetailResponse updateOrderStatus(String orderNumber, OrderStatus targetStatus) {
        if (targetStatus == null) {
            throw new BadRequestException("Order status is required.");
        }

        String normalized = normalizeOrderNumber(orderNumber);
        Order lockedOrder = orderRepository.findByOrderNumberForUpdate(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));

        initializeOrderGraph(lockedOrder);
        if (lockedOrder.getUser() != null) {
            Hibernate.initialize(lockedOrder.getUser());
        }

        OrderStatus currentStatus = lockedOrder.getStatus();
        if (currentStatus == targetStatus) {
            throw new BadRequestException("Order is already in status " + currentStatus + ".");
        }

        List<SellerOrder> subOrders = lockedOrder.getSellerOrders();
        if (subOrders == null || subOrders.isEmpty()) {
            return applyLegacyFlatOrderTransition(lockedOrder, currentStatus, targetStatus);
        }

        Instant now = Instant.now();
        if (targetStatus == OrderStatus.CANCELLED) {
            if (currentStatus == OrderStatus.PENDING_PAYMENT) {
                paymentAuditService.restoreInventoryAndCancelOrder(lockedOrder, "Cancelled by administrator");
                return buildAdminDetailResponse(lockedOrder);
            }

            List<SellerOrder> activeSubOrders = subOrders.stream()
                    .filter(so -> so.getStatus() != OrderStatus.CANCELLED)
                    .toList();
            if (activeSubOrders.isEmpty()) {
                throw new BadRequestException("Order is already cancelled.");
            }
            for (SellerOrder subOrder : activeSubOrders) {
                ensureCodShipmentNotCollected(lockedOrder, subOrder);
            }
            for (SellerOrder subOrder : activeSubOrders) {
                if (subOrder.getStatus() == OrderStatus.SHIPPED || subOrder.getStatus() == OrderStatus.DELIVERED) {
                    throw new BadRequestException(
                            "Cannot cancel order because shipment " + subOrder.getSubOrderNumber()
                                    + " is already " + subOrder.getStatus() + "."
                    );
                }
            }
            for (SellerOrder subOrder : activeSubOrders) {
                OrderStatus previous = subOrder.getStatus();
                paymentAuditService.restoreInventoryForSellerOrder(subOrder);
                OrderFulfillmentSupport.applySubOrderTransition(
                        subOrder,
                        OrderStatus.CANCELLED,
                        null,
                        null,
                        "Cancelled by administrator",
                        now
                );
                notifyShipmentChanged(subOrder, previous, OrderStatus.CANCELLED);
            }
            OrderFulfillmentSupport.recalculateParentStatus(lockedOrder);
            recalculateCodPaymentStatus(lockedOrder);
            Order savedOrder = orderRepository.save(lockedOrder);
            flagPaidCancellationReview(
                    savedOrder,
                    "Paid order cancelled by administrator; customer refund review required (manual until automated refunds are enabled)."
            );
            return buildAdminDetailResponse(savedOrder);
        }

        List<SellerOrder> activeSubOrders = subOrders.stream()
                .filter(so -> so.getStatus() != OrderStatus.CANCELLED)
                .toList();
        if (activeSubOrders.isEmpty()) {
            throw new BadRequestException("Cannot transition a cancelled order.");
        }
        for (SellerOrder subOrder : activeSubOrders) {
            List<OrderStatus> allowed = OrderFulfillmentSupport.getAllowedNextStatusesForAdmin(subOrder.getStatus());
            if (!allowed.contains(targetStatus)) {
                throw new BadRequestException(
                        "Cannot bulk transition order because shipment " + subOrder.getSubOrderNumber()
                                + " (" + subOrder.getStatus() + ") cannot move to " + targetStatus
                                + ". Update individual seller shipments instead."
                );
            }
        }

        for (SellerOrder subOrder : activeSubOrders) {
            OrderStatus previous = subOrder.getStatus();
            OrderFulfillmentSupport.applySubOrderTransition(
                    subOrder,
                    targetStatus,
                    null,
                    null,
                    null,
                    now
            );
            notifyShipmentChanged(subOrder, previous, targetStatus);
        }
        OrderFulfillmentSupport.recalculateParentStatus(lockedOrder);
        Order savedOrder = orderRepository.save(lockedOrder);
        return buildAdminDetailResponse(savedOrder);
    }

    /**
     * Transitions an individual seller shipment within a parent order under a parent row lock,
     * restoring stock strictly for that shipment on cancellation without marking paid orders settled.
     */
    @Transactional
    public AdminOrderDetailResponse updateSellerOrderStatus(
            String orderNumber,
            String subOrderNumber,
            UpdateOrderStatusRequest request
    ) {
        if (request == null || request.status() == null) {
            throw new BadRequestException("Order status is required.");
        }

        String normalizedOrderNo = normalizeOrderNumber(orderNumber);
        String normalizedSubNo = normalizeSubOrderNumber(subOrderNumber);

        Order lockedOrder = orderRepository.findByOrderNumberForUpdate(normalizedOrderNo)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));

        initializeOrderGraph(lockedOrder);
        if (lockedOrder.getUser() != null) {
            Hibernate.initialize(lockedOrder.getUser());
        }

        SellerOrder targetSubOrder = lockedOrder.getSellerOrders().stream()
                .filter(so -> so.getSubOrderNumber().equalsIgnoreCase(normalizedSubNo))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Seller shipment not found inside this order."));

        OrderStatus currentSubStatus = targetSubOrder.getStatus();
        OrderStatus targetStatus = request.status();
        if (currentSubStatus == targetStatus) {
            throw new BadRequestException("Shipment is already in status " + currentSubStatus + ".");
        }

        List<OrderStatus> allowedNext = OrderFulfillmentSupport.getAllowedNextStatusesForAdmin(currentSubStatus);
        if (!allowedNext.contains(targetStatus)) {
            throw new BadRequestException(
                    "Invalid shipment status transition from " + currentSubStatus + " to " + targetStatus + "."
            );
        }

        Instant now = Instant.now();
        if (targetStatus == OrderStatus.CANCELLED) {
            if (currentSubStatus == OrderStatus.PENDING_PAYMENT) {
                if (lockedOrder.getSellerOrders().size() > 1) {
                    throw new BadRequestException(
                            "Pending-payment Razorpay orders cannot be partially cancelled per seller; cancel the parent order instead."
                    );
                }
                paymentAuditService.restoreInventoryAndCancelOrder(lockedOrder, "Cancelled by administrator");
                return buildAdminDetailResponse(lockedOrder);
            }

            ensureCodShipmentNotCollected(lockedOrder, targetSubOrder);

            paymentAuditService.restoreInventoryForSellerOrder(targetSubOrder);
            String reason = OrderFulfillmentSupport.normalizeOptional(request.cancellationReason());
            OrderFulfillmentSupport.applySubOrderTransition(
                    targetSubOrder,
                    OrderStatus.CANCELLED,
                    null,
                    null,
                    reason != null ? reason : "Cancelled by administrator",
                    now
            );
            notifyShipmentChanged(targetSubOrder, currentSubStatus, OrderStatus.CANCELLED);
            OrderFulfillmentSupport.recalculateParentStatus(lockedOrder);
            recalculateCodPaymentStatus(lockedOrder);
            Order savedOrder = orderRepository.save(lockedOrder);
            flagPaidCancellationReview(
                    savedOrder,
                    "Paid shipment " + targetSubOrder.getSubOrderNumber()
                            + " cancelled by administrator; customer refund review required."
            );
            return buildAdminDetailResponse(savedOrder);
        }

        OrderFulfillmentSupport.applySubOrderTransition(
                targetSubOrder,
                targetStatus,
                request.trackingNumber(),
                request.carrierName(),
                null,
                now
        );
        notifyShipmentChanged(targetSubOrder, currentSubStatus, targetStatus);
        OrderFulfillmentSupport.recalculateParentStatus(lockedOrder);
        Order savedOrder = orderRepository.save(lockedOrder);
        return buildAdminDetailResponse(savedOrder);
    }

    public List<OrderStatus> getAllowedNextStatuses(OrderStatus currentStatus) {
        return OrderFulfillmentSupport.getAllowedNextStatusesForAdmin(currentStatus);
    }

    private void notifyShipmentChanged(SellerOrder shipment, OrderStatus previous, OrderStatus current) {
        if (notifications != null) {
            notifications.shipmentChanged(shipment, previous, current);
        }
    }

    private AdminOrderDetailResponse applyLegacyFlatOrderTransition(
            Order lockedOrder,
            OrderStatus currentStatus,
            OrderStatus targetStatus
    ) {
        List<OrderStatus> allowedNext = getAllowedNextStatuses(currentStatus);
        if (!allowedNext.contains(targetStatus)) {
            throw new BadRequestException(
                    "Invalid order status transition from " + currentStatus + " to " + targetStatus + "."
            );
        }

        Order savedOrder;
        if (targetStatus == OrderStatus.CANCELLED) {
            if (currentStatus == OrderStatus.PENDING_PAYMENT) {
                paymentAuditService.restoreInventoryAndCancelOrder(lockedOrder, "Cancelled by administrator");
                savedOrder = lockedOrder;
            } else {
                paymentAuditService.restoreInventoryForOrder(lockedOrder);
                lockedOrder.setStatus(OrderStatus.CANCELLED);
                savedOrder = orderRepository.save(lockedOrder);
                flagPaidCancellationReview(
                        savedOrder,
                        "Paid order cancelled by administrator; customer refund review required."
                );
            }
        } else {
            lockedOrder.setStatus(targetStatus);
            savedOrder = orderRepository.save(lockedOrder);
        }

        return buildAdminDetailResponse(savedOrder);
    }

    private AdminOrderDetailResponse buildAdminDetailResponse(Order order) {
        List<OrderStatus> allowedNext = computeBulkAllowedNextStatuses(order);
        List<Payment> payments = paymentRepository != null
                ? paymentRepository.findByOrderIdOrderByCreatedAtDesc(order.getId())
                : List.of();
        return OrderMapper.toAdminDetailResponse(order, allowedNext, payments);
    }

    private List<OrderStatus> computeBulkAllowedNextStatuses(Order order) {
        List<SellerOrder> subOrders = order.getSellerOrders();
        if (subOrders == null || subOrders.isEmpty()) {
            return getAllowedNextStatuses(order.getStatus());
        }
        List<SellerOrder> active = subOrders.stream()
                .filter(so -> so.getStatus() != OrderStatus.CANCELLED)
                .toList();
        if (active.isEmpty()) {
            return List.of();
        }
        List<OrderStatus> intersection = new ArrayList<>(
                OrderFulfillmentSupport.getAllowedNextStatusesForAdmin(active.get(0).getStatus())
        );
        for (int i = 1; i < active.size(); i++) {
            List<OrderStatus> allowedForSub = OrderFulfillmentSupport.getAllowedNextStatusesForAdmin(
                    active.get(i).getStatus()
            );
            intersection.retainAll(allowedForSub);
        }
        if (order.getPaymentMethod() == PaymentMethod.COD
                && active.stream().anyMatch(this::hasCodCollection)) {
            intersection.remove(OrderStatus.CANCELLED);
        }
        return List.copyOf(intersection);
    }

    private void ensureCodShipmentNotCollected(Order parent, SellerOrder subOrder) {
        if (parent.getPaymentMethod() == PaymentMethod.COD
                && codCollectionService != null) {
            codCollectionService.ensureNotCollected(subOrder);
        }
    }

    private boolean hasCodCollection(SellerOrder subOrder) {
        return subOrder.getCodCollection() != null;
    }

    private void recalculateCodPaymentStatus(Order order) {
        if (codCollectionService != null && order.getPaymentMethod() == PaymentMethod.COD) {
            codCollectionService.recalculateParentPaymentStatus(order);
        }
    }

    private void flagPaidCancellationReview(Order order, String note) {
        if (paymentRepository == null || order.getPaymentStatus() != PaymentStatus.PAID) {
            return;
        }
        List<Payment> payments = paymentRepository.findByOrderIdOrderByCreatedAtDesc(order.getId());
        boolean changed = false;
        for (Payment payment : payments) {
            if (payment.getStatus() == PaymentStatus.PAID) {
                payment.flagManualReview(note);
                changed = true;
            }
        }
        if (changed) {
            paymentRepository.saveAll(payments);
        }
    }

    private static void initializeOrderGraph(Order order) {
        Hibernate.initialize(order.getItems());
        Hibernate.initialize(order.getSellerOrders());
        for (SellerOrder subOrder : order.getSellerOrders()) {
            Hibernate.initialize(subOrder.getItems());
            Hibernate.initialize(subOrder.getSeller());
        }
    }

    private Specification<Order> buildOrderSpecification(
            String search,
            OrderStatus status,
            PaymentMethod paymentMethod,
            PaymentStatus paymentStatus,
            Long sellerId
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                Predicate orderNumberMatch = cb.like(cb.lower(root.get("orderNumber")), pattern);
                Predicate customerEmailMatch = cb.like(cb.lower(root.get("customerEmail")), pattern);
                predicates.add(cb.or(orderNumberMatch, customerEmailMatch));
            }

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            if (paymentMethod != null) {
                if (paymentMethod == PaymentMethod.COD) {
                    predicates.add(
                            cb.or(
                                    cb.equal(root.get("paymentMethod"), PaymentMethod.COD),
                                    cb.isNull(root.get("paymentMethod"))
                            )
                    );
                } else {
                    predicates.add(cb.equal(root.get("paymentMethod"), paymentMethod));
                }
            }

            if (paymentStatus != null) {
                predicates.add(cb.equal(root.get("paymentStatus"), paymentStatus));
            }

            if (sellerId != null) {
                query.distinct(true);
                Join<Order, SellerOrder> sellerOrdersJoin = root.join("sellerOrders", JoinType.INNER);
                predicates.add(cb.equal(sellerOrdersJoin.get("seller").get("id"), sellerId));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static Sort.Direction parseSortDirection(String sortDir) {
        if (sortDir == null || sortDir.isBlank() || "desc".equalsIgnoreCase(sortDir.trim())) {
            return Sort.Direction.DESC;
        }
        if ("asc".equalsIgnoreCase(sortDir.trim())) {
            return Sort.Direction.ASC;
        }
        throw new BadRequestException("Unsupported sortDir value: " + sortDir + ". Use 'asc' or 'desc'.");
    }

    private static String normalizeOrderNumber(String orderNumber) {
        if (orderNumber == null || orderNumber.isBlank()) {
            throw new BadRequestException("Order number is required.");
        }
        return orderNumber.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeSubOrderNumber(String subOrderNumber) {
        if (subOrderNumber == null || subOrderNumber.isBlank()) {
            throw new BadRequestException("Seller shipment number is required.");
        }
        return subOrderNumber.trim().toUpperCase(Locale.ROOT);
    }
}
