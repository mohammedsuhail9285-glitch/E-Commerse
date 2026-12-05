package com.ecommerce.service;

import com.ecommerce.dto.AdminOrderDetailResponse;
import com.ecommerce.dto.AdminOrderSummaryResponse;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.repository.OrderRepository;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.hibernate.Hibernate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrative order querying, filtering, detail inspection, and strict lifecycle
 * state-machine transitions with concurrency-safe stock restoration on cancellation.
 */
@Service
@Transactional(readOnly = true)
public class AdminOrderService {

    private static final int MAX_PAGE_SIZE = 50;

    private static final Map<OrderStatus, List<OrderStatus>> ALLOWED_TRANSITIONS = Map.of(
            OrderStatus.PENDING_PAYMENT, List.of(OrderStatus.CANCELLED),
            OrderStatus.PLACED, List.of(OrderStatus.CONFIRMED, OrderStatus.CANCELLED),
            OrderStatus.CONFIRMED, List.of(OrderStatus.PROCESSING, OrderStatus.SHIPPED, OrderStatus.CANCELLED),
            OrderStatus.PROCESSING, List.of(OrderStatus.SHIPPED, OrderStatus.CANCELLED),
            OrderStatus.SHIPPED, List.of(OrderStatus.DELIVERED),
            OrderStatus.DELIVERED, List.of(),
            OrderStatus.CANCELLED, List.of()
    );

    private final OrderRepository orderRepository;
    private final PaymentAuditService paymentAuditService;

    public AdminOrderService(OrderRepository orderRepository, PaymentAuditService paymentAuditService) {
        this.orderRepository = orderRepository;
        this.paymentAuditService = paymentAuditService;
    }

    /**
     * Retrieves paginated orders with optional search (order number / customer email),
     * status/payment filters, and creation-date sorting.
     */
    public PagedResponse<AdminOrderSummaryResponse> getOrders(
            String search,
            OrderStatus status,
            PaymentMethod paymentMethod,
            PaymentStatus paymentStatus,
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

        Specification<Order> spec = buildOrderSpecification(search, status, paymentMethod, paymentStatus);
        Page<AdminOrderSummaryResponse> mappedPage = orderRepository.findAll(spec, pageable)
                .map(OrderMapper::toAdminSummaryResponse);

        return PagedResponse.from(mappedPage);
    }

    /**
     * Retrieves complete details and valid next transitions for a single order.
     */
    public AdminOrderDetailResponse getOrderDetails(String orderNumber) {
        String normalized = normalizeOrderNumber(orderNumber);
        Order order = orderRepository.findByOrderNumberIgnoreCase(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));
        return OrderMapper.toAdminDetailResponse(order, getAllowedNextStatuses(order.getStatus()));
    }

    /**
     * Validates and applies an administrative order status transition under a pessimistic row lock.
     * Cancelling an active unshipped order restores product inventory atomically once while leaving
     * historical payment records and verified payment statuses intact.
     */
    @Transactional
    public AdminOrderDetailResponse updateOrderStatus(String orderNumber, OrderStatus targetStatus) {
        if (targetStatus == null) {
            throw new BadRequestException("Order status is required.");
        }

        String normalized = normalizeOrderNumber(orderNumber);
        Order lockedOrder = orderRepository.findByOrderNumberForUpdate(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));

        Hibernate.initialize(lockedOrder.getItems());
        if (lockedOrder.getUser() != null) {
            Hibernate.initialize(lockedOrder.getUser());
        }

        OrderStatus currentStatus = lockedOrder.getStatus();
        if (currentStatus == targetStatus) {
            throw new BadRequestException("Order is already in status " + currentStatus + ".");
        }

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
            }
        } else {
            lockedOrder.setStatus(targetStatus);
            savedOrder = orderRepository.save(lockedOrder);
        }

        return OrderMapper.toAdminDetailResponse(savedOrder, getAllowedNextStatuses(savedOrder.getStatus()));
    }

    /**
     * Exposes valid next transitions for the given current status.
     */
    public List<OrderStatus> getAllowedNextStatuses(OrderStatus currentStatus) {
        if (currentStatus == null) {
            return List.of();
        }
        return ALLOWED_TRANSITIONS.getOrDefault(currentStatus, List.of());
    }

    private Specification<Order> buildOrderSpecification(
            String search,
            OrderStatus status,
            PaymentMethod paymentMethod,
            PaymentStatus paymentStatus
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
}
