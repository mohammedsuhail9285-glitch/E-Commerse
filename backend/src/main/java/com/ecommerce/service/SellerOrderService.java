package com.ecommerce.service;

import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.SellerOrderPayloads.SellerOrderDashboardStatsResponse;
import com.ecommerce.dto.SellerOrderPayloads.SellerOrderDetailResponse;
import com.ecommerce.dto.SellerOrderPayloads.SellerOrderSummaryResponse;
import com.ecommerce.dto.UpdateOrderStatusRequest;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.SellerOrderRepository;
import com.ecommerce.repository.SellerOrderRepository.SellerOrderStatusCountProjection;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.hibernate.Hibernate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seller-scoped order fulfilment service. Every read and write operation derives seller identity
 * strictly from the authenticated user, excludes unpaid checkout drafts, protects buyer email
 * privacy, and locks the parent order first before updating stock or shipment status.
 */
@Service
@Transactional(readOnly = true)
public class SellerOrderService {

    private static final Logger log = LoggerFactory.getLogger(SellerOrderService.class);
    private static final int MAX_PAGE_SIZE = 50;

    private final SellerOrderRepository sellerOrderRepository;
    private final OrderRepository orderRepository;
    private final SellerAccountService sellerAccountService;
    private final PaymentAuditService paymentAuditService;
    private final CodCollectionService codCollectionService;
    private final NotificationService notifications;

    public SellerOrderService(
            SellerOrderRepository sellerOrderRepository,
            OrderRepository orderRepository,
            SellerAccountService sellerAccountService,
            PaymentAuditService paymentAuditService
    ) {
        this(sellerOrderRepository, orderRepository, sellerAccountService, paymentAuditService, null, null);
    }

    public SellerOrderService(
            SellerOrderRepository sellerOrderRepository,
            OrderRepository orderRepository,
            SellerAccountService sellerAccountService,
            PaymentAuditService paymentAuditService,
            CodCollectionService codCollectionService
    ) {
        this(sellerOrderRepository, orderRepository, sellerAccountService,
                paymentAuditService, codCollectionService, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public SellerOrderService(
            SellerOrderRepository sellerOrderRepository,
            OrderRepository orderRepository,
            SellerAccountService sellerAccountService,
            PaymentAuditService paymentAuditService,
            CodCollectionService codCollectionService,
            NotificationService notifications
    ) {
        this.sellerOrderRepository = sellerOrderRepository;
        this.orderRepository = orderRepository;
        this.sellerAccountService = sellerAccountService;
        this.paymentAuditService = paymentAuditService;
        this.codCollectionService = codCollectionService;
        this.notifications = notifications;
    }

    public SellerOrderDashboardStatsResponse getSellerOrderDashboardStats(Long userId) {
        Seller seller = sellerAccountService.requireReadableSeller(userId);
        Map<OrderStatus, Long> counts = new EnumMap<>(OrderStatus.class);
        for (OrderStatus status : OrderStatus.values()) {
            counts.put(status, 0L);
        }

        long total = 0L;
        for (SellerOrderStatusCountProjection projection :
                sellerOrderRepository.countOperationalOrdersByStatus(seller.getId())) {
            if (projection.getStatus() != null) {
                counts.put(projection.getStatus(), projection.getTotal());
                total += projection.getTotal();
            }
        }

        long placed = counts.get(OrderStatus.PLACED);
        long confirmed = counts.get(OrderStatus.CONFIRMED);
        long processing = counts.get(OrderStatus.PROCESSING);
        long shipped = counts.get(OrderStatus.SHIPPED);
        long delivered = counts.get(OrderStatus.DELIVERED);
        long cancelled = counts.get(OrderStatus.CANCELLED);
        long actionable = placed + confirmed + processing;

        BigDecimal grossRevenue = safeMoney(
                sellerOrderRepository.sumPaidGrossRevenueBySellerId(seller.getId(), PaymentStatus.PAID)
        );
        BigDecimal netEarnings = safeMoney(
                sellerOrderRepository.sumPaidNetEarningsBySellerId(seller.getId(), PaymentStatus.PAID)
        );

        return new SellerOrderDashboardStatsResponse(
                total,
                placed,
                confirmed,
                processing,
                shipped,
                delivered,
                cancelled,
                actionable,
                grossRevenue,
                netEarnings
        );
    }

    public PagedResponse<SellerOrderSummaryResponse> getSellerOrders(
            Long userId,
            String search,
            OrderStatus status,
            PaymentMethod paymentMethod,
            PaymentStatus paymentStatus,
            String sortDir,
            int page,
            int size
    ) {
        Seller seller = sellerAccountService.requireReadableSeller(userId);
        if (page < 0) {
            throw new BadRequestException("Page index must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
        if (status == OrderStatus.PENDING_PAYMENT) {
            throw new BadRequestException("Unpaid pending-payment drafts are not visible to sellers.");
        }

        Sort.Direction direction = parseSortDirection(sortDir);
        Sort sort = Sort.by(direction, "createdAt").and(Sort.by(direction, "id"));
        Pageable pageable = PageRequest.of(page, size, sort);

        Specification<SellerOrder> spec = buildSpecification(
                seller.getId(),
                search,
                status,
                paymentMethod,
                paymentStatus
        );
        Page<SellerOrderSummaryResponse> pageResult = sellerOrderRepository.findAll(spec, pageable)
                .map(OrderMapper::toSellerSummaryResponse);
        return PagedResponse.from(pageResult);
    }

    public SellerOrderDetailResponse getSellerOrderDetails(Long userId, String subOrderNumber) {
        Seller seller = sellerAccountService.requireReadableSeller(userId);
        String normalized = normalizeSubOrderNumber(subOrderNumber);

        SellerOrder subOrder = sellerOrderRepository
                .findBySubOrderNumberIgnoreCaseAndSellerId(normalized, seller.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Seller order not found."));

        if (!isVisibleToSeller(subOrder)) {
            throw new ResourceNotFoundException("Seller order not found.");
        }
        return OrderMapper.toSellerDetailResponse(subOrder);
    }

    /**
     * Transitions an operational seller's own shipment under a pessimistic parent-order lock,
     * restoring stock strictly for this shipment on eligible unpaid cancellations.
     */
    @Transactional
    public SellerOrderDetailResponse updateSellerOrderStatus(
            Long userId,
            String subOrderNumber,
            UpdateOrderStatusRequest request
    ) {
        if (request == null || request.status() == null) {
            throw new BadRequestException("Order status is required.");
        }

        Seller seller = sellerAccountService.requireOperationalSeller(userId);
        String normalized = normalizeSubOrderNumber(subOrderNumber);

        SellerOrder initialLookup = sellerOrderRepository
                .findBySubOrderNumberIgnoreCaseAndSellerId(normalized, seller.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Seller order not found."));

        if (!isVisibleToSeller(initialLookup)) {
            throw new ResourceNotFoundException("Seller order not found.");
        }

        Order lockedParent = orderRepository
                .findByOrderNumberForUpdate(initialLookup.getParentOrder().getOrderNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Parent order not found."));

        Hibernate.initialize(lockedParent.getSellerOrders());
        SellerOrder lockedSubOrder = lockedParent.getSellerOrders().stream()
                .filter(so -> so.getSeller() != null
                        && so.getSeller().getId().equals(seller.getId())
                        && so.getSubOrderNumber().equalsIgnoreCase(normalized))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Seller order not found."));

        Hibernate.initialize(lockedSubOrder.getItems());

        OrderStatus currentStatus = lockedSubOrder.getStatus();
        OrderStatus targetStatus = request.status();
        if (currentStatus == targetStatus) {
            throw new BadRequestException("Shipment is already in status " + currentStatus + ".");
        }

        if (!isVisibleToSeller(lockedSubOrder)) {
            throw new BadRequestException("Unpaid pending-payment shipments cannot be modified by sellers.");
        }

        PaymentStatus paymentStatus = lockedParent.getPaymentStatus();
        Instant now = Instant.now();

        if (targetStatus == OrderStatus.CANCELLED) {
            if (paymentStatus == PaymentStatus.PAID) {
                throw new ForbiddenOperationException(
                        "Paid orders cannot be cancelled directly by sellers yet. Please contact an administrator to handle cancellation and refund."
                );
            }
            if (!OrderFulfillmentSupport.isSellerCancellable(currentStatus, paymentStatus)) {
                throw new BadRequestException(
                        "Invalid shipment cancellation from status " + currentStatus + "."
                );
            }
            if (lockedParent.getPaymentMethod() == PaymentMethod.COD && codCollectionService != null) {
                codCollectionService.ensureNotCollected(lockedSubOrder);
            }
            paymentAuditService.restoreInventoryForSellerOrder(lockedSubOrder);
            String reason = OrderFulfillmentSupport.normalizeOptional(request.cancellationReason());
            OrderFulfillmentSupport.applySubOrderTransition(
                    lockedSubOrder,
                    OrderStatus.CANCELLED,
                    null,
                    null,
                    reason != null ? reason : "Cancelled by seller",
                    now
            );
        } else {
            List<OrderStatus> allowed = OrderFulfillmentSupport.getAllowedNextStatusesForSeller(
                    currentStatus,
                    paymentStatus
            );
            if (!allowed.contains(targetStatus)) {
                throw new BadRequestException(
                        "Invalid shipment status transition from " + currentStatus + " to " + targetStatus + "."
                );
            }
            OrderFulfillmentSupport.applySubOrderTransition(
                    lockedSubOrder,
                    targetStatus,
                    request.trackingNumber(),
                    request.carrierName(),
                    null,
                    now
            );
        }

        OrderFulfillmentSupport.recalculateParentStatus(lockedParent);
        if (targetStatus == OrderStatus.CANCELLED
                && lockedParent.getPaymentMethod() == PaymentMethod.COD
                && codCollectionService != null) {
            codCollectionService.recalculateParentPaymentStatus(lockedParent);
        }
        orderRepository.save(lockedParent);
        if (notifications != null) {
            notifications.shipmentChanged(lockedSubOrder, currentStatus, targetStatus);
        }

        log.info("Seller id={} transitioned subOrder={} from {} to {} (parent {} now {}).",
                seller.getId(), lockedSubOrder.getSubOrderNumber(), currentStatus, targetStatus,
                lockedParent.getOrderNumber(), lockedParent.getStatus());

        return OrderMapper.toSellerDetailResponse(lockedSubOrder);
    }

    private static boolean isVisibleToSeller(SellerOrder subOrder) {
        if (subOrder == null || subOrder.getStatus() == OrderStatus.PENDING_PAYMENT) {
            return false;
        }
        Order parent = subOrder.getParentOrder();
        if (subOrder.getStatus() == OrderStatus.CANCELLED
                && parent != null
                && parent.getPaymentMethod() == PaymentMethod.RAZORPAY
                && subOrder.getConfirmedAt() == null) {
            return false;
        }
        return true;
    }

    private Specification<SellerOrder> buildSpecification(
            Long sellerId,
            String search,
            OrderStatus status,
            PaymentMethod paymentMethod,
            PaymentStatus paymentStatus
    ) {
        return (root, query, cb) -> {
            Join<SellerOrder, Order> parent = root.join("parentOrder", JoinType.INNER);
            List<Predicate> predicates = new ArrayList<>();

            predicates.add(cb.equal(root.get("seller").get("id"), sellerId));
            predicates.add(cb.notEqual(root.get("status"), OrderStatus.PENDING_PAYMENT));

            Predicate abandonedRazorpay = cb.and(
                    cb.equal(root.get("status"), OrderStatus.CANCELLED),
                    cb.equal(parent.get("paymentMethod"), PaymentMethod.RAZORPAY),
                    cb.isNull(root.get("confirmedAt"))
            );
            predicates.add(cb.not(abandonedRazorpay));

            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                // Deliberately excludes parentOrder.customerEmail to protect buyer email privacy.
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("subOrderNumber")), pattern),
                        cb.like(cb.lower(parent.get("orderNumber")), pattern),
                        cb.like(cb.lower(parent.get("customerName")), pattern)
                ));
            }

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (paymentMethod != null) {
                if (paymentMethod == PaymentMethod.COD) {
                    predicates.add(cb.or(
                            cb.equal(parent.get("paymentMethod"), PaymentMethod.COD),
                            cb.isNull(parent.get("paymentMethod"))
                    ));
                } else {
                    predicates.add(cb.equal(parent.get("paymentMethod"), paymentMethod));
                }
            }
            if (paymentStatus != null) {
                predicates.add(cb.equal(parent.get("paymentStatus"), paymentStatus));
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

    private static String normalizeSubOrderNumber(String subOrderNumber) {
        if (subOrderNumber == null || subOrderNumber.isBlank()) {
            throw new BadRequestException("Seller order number is required.");
        }
        return subOrderNumber.trim().toUpperCase(Locale.ROOT);
    }

    private static BigDecimal safeMoney(BigDecimal value) {
        return (value != null ? value : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }
}
