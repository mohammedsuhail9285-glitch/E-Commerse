package com.ecommerce.service;

import com.ecommerce.dto.CreateOrderRequest;
import com.ecommerce.dto.OrderItemRequest;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.OrderSummaryResponse;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductApprovalStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.exception.InsufficientStockException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.OrderFulfillmentSupport.CommissionBreakdown;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.hibernate.Hibernate;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional business logic for authoritative guest checkout, pessimistic stock locking,
 * snapshot persistence, and verified guest order lookup.
 */
@Service
@Transactional(readOnly = true)
public class OrderService {

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final ProductRepository productRepository;
    private final OrderNumberGenerator orderNumberGenerator;
    private final NotificationService notifications;

    public OrderService(
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            ProductRepository productRepository,
            OrderNumberGenerator orderNumberGenerator
    ) {
        this(orderRepository, paymentRepository, productRepository, orderNumberGenerator, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public OrderService(
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            ProductRepository productRepository,
            OrderNumberGenerator orderNumberGenerator,
            NotificationService notifications
    ) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.productRepository = productRepository;
        this.orderNumberGenerator = orderNumberGenerator;
        this.notifications = notifications;
    }

    /**
     * Wraps an order creation result so callers can distinguish fresh creation vs idempotent replay.
     */
    public record OrderPlacementResult(OrderResponse order, boolean created) {
    }

    @Transactional
    public OrderPlacementResult placeOrder(CreateOrderRequest request) {
        return placeOrder(request, null);
    }

    /**
     * Validates stock with pessimistic row locks, recalculates authoritative INR prices from
     * PostgreSQL, decrements stock, and persists the order + item snapshots atomically.
     * When a customer is logged in, links the order to their account.
     */
    @Transactional
    public OrderPlacementResult placeOrder(CreateOrderRequest request, User authenticatedUser) {
        if (request.paymentMethod() == PaymentMethod.RAZORPAY) {
            throw new BadRequestException("Razorpay orders must be created via /api/payments/create-order.");
        }

        String normalizedEmail = request.customerEmail().trim().toLowerCase(Locale.ROOT);
        String idempotencyKey = normalizeOptionalKey(request.idempotencyKey());

        if (idempotencyKey != null) {
            Optional<Order> existing = orderRepository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                Order existingOrder = existing.get();
                validateIdempotencyOwnership(existingOrder, normalizedEmail, authenticatedUser);
                if (existingOrder.getPaymentMethod() == PaymentMethod.RAZORPAY) {
                    throw new BadRequestException(
                            "This idempotency key belongs to an online Razorpay order. Complete payment via /api/payments/create-order."
                    );
                }
                initializeOrderHierarchy(existingOrder);
                return new OrderPlacementResult(OrderMapper.toResponse(existingOrder), false);
            }
        }

        Order savedOrder = createLockedOrderEntity(
                request,
                authenticatedUser,
                OrderStatus.PLACED,
                PaymentStatus.UNPAID,
                PaymentMethod.COD,
                null
        );

        Payment codPayment = new Payment();
        codPayment.setOrder(savedOrder);
        codPayment.setProvider("CASH_ON_DELIVERY");
        codPayment.setPaymentMethod(PaymentMethod.COD);
        codPayment.setAmountInr(savedOrder.getTotalAmount());
        codPayment.setAmountPaise(savedOrder.getTotalAmount().multiply(BigDecimal.valueOf(100)).longValueExact());
        codPayment.setCurrency("INR");
        codPayment.setStatus(PaymentStatus.UNPAID);
        paymentRepository.save(codPayment);
        if (notifications != null) {
            notifications.orderPlaced(savedOrder);
        }

        return new OrderPlacementResult(OrderMapper.toResponse(savedOrder), true);
    }

    /**
     * Creates a new order in PENDING_PAYMENT state while reserving inventory once under pessimistic locks.
     */
    @Transactional
    public Order createPendingPaymentOrder(
            CreateOrderRequest request,
            User authenticatedUser,
            Instant paymentExpiresAt
    ) {
        return createLockedOrderEntity(
                request,
                authenticatedUser,
                OrderStatus.PENDING_PAYMENT,
                PaymentStatus.PENDING,
                PaymentMethod.RAZORPAY,
                paymentExpiresAt
        );
    }

    public void validateIdempotencyOwnership(Order existingOrder, String normalizedEmail, User authenticatedUser) {
        if (!existingOrder.getCustomerEmail().equalsIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException(
                    "Idempotency key has already been used for a different order."
            );
        }
        if (existingOrder.getUser() != null
                && (authenticatedUser == null
                || !existingOrder.getUser().getId().equals(authenticatedUser.getId()))) {
            throw new DuplicateResourceException(
                    "Idempotency key has already been used by another account."
            );
        }
    }

    private Order createLockedOrderEntity(
            CreateOrderRequest request,
            User authenticatedUser,
            OrderStatus initialOrderStatus,
            PaymentStatus initialPaymentStatus,
            PaymentMethod paymentMethod,
            Instant paymentExpiresAt
    ) {
        String normalizedEmail = request.customerEmail().trim().toLowerCase(Locale.ROOT);
        String idempotencyKey = normalizeOptionalKey(request.idempotencyKey());

        // Aggregate duplicate productId rows and sort keys ascending for deadlock-free row locking
        Map<Long, Integer> requestedQuantities = new TreeMap<>();
        for (OrderItemRequest itemReq : request.items()) {
            requestedQuantities.merge(itemReq.productId(), itemReq.quantity(), Integer::sum);
        }

        List<Long> sortedIds = List.copyOf(requestedQuantities.keySet());
        List<Product> lockedProducts = productRepository.findAllByIdInForUpdate(sortedIds);

        Map<Long, Product> productMap = lockedProducts.stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));

        for (Long productId : sortedIds) {
            if (!productMap.containsKey(productId)) {
                throw new ResourceNotFoundException("Product not found with id: " + productId);
            }
        }

        Order order = new Order();
        String orderNumber = orderNumberGenerator.nextOrderNumber();
        order.setOrderNumber(orderNumber);
        order.setIdempotencyKey(idempotencyKey);
        if (authenticatedUser != null) {
            order.setUser(authenticatedUser);
        }
        order.setCustomerName(request.customerName().trim());
        order.setCustomerEmail(normalizedEmail);
        order.setCustomerPhone(request.customerPhone().trim());
        order.setShippingAddress(OrderMapper.toEmbeddedAddress(request.shippingAddress()));
        order.setStatus(initialOrderStatus);
        order.setPaymentMethod(paymentMethod);
        order.setPaymentStatus(initialPaymentStatus);
        order.setPaymentExpiresAt(paymentExpiresAt);

        BigDecimal subtotalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        int totalUnits = 0;

        // Group locked products deterministically by sellerId so split shipments preserve
        // repeatable ordering and zero cross-seller item leakage.
        Map<Long, List<ValidatedLineItem>> sellerGroups = new TreeMap<>();

        for (Long productId : sortedIds) {
            Product product = productMap.get(productId);
            int requestedQty = requestedQuantities.get(productId);

            if (!Boolean.TRUE.equals(product.getActive())) {
                throw new BadRequestException(
                        "Product '" + product.getName() + "' is inactive and cannot be ordered."
                );
            }
            if (product.getApprovalStatus() != ProductApprovalStatus.APPROVED) {
                throw new BadRequestException(
                        "Product '" + product.getName() + "' is pending review or not approved for purchase."
                );
            }
            if (product.getSeller() == null || !product.getSeller().isOperational()) {
                throw new BadRequestException(
                        "Seller for product '" + product.getName() + "' is currently unavailable and cannot fulfill orders."
                );
            }

            int availableStock = product.getStockQuantity() == null ? 0 : product.getStockQuantity();
            if (availableStock < requestedQty) {
                throw new InsufficientStockException(
                        "Insufficient stock for '" + product.getName()
                                + "'. Available: " + availableStock
                                + ", requested: " + requestedQty + "."
                );
            }

            product.setStockQuantity(availableStock - requestedQty);

            BigDecimal unitPrice = product.getPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineSubtotal = unitPrice
                    .multiply(BigDecimal.valueOf(requestedQty))
                    .setScale(2, RoundingMode.HALF_UP);

            sellerGroups.computeIfAbsent(product.getSeller().getId(), ignored -> new ArrayList<>())
                    .add(new ValidatedLineItem(product, requestedQty, unitPrice, lineSubtotal));
        }

        int shipmentSeq = 1;
        for (List<ValidatedLineItem> groupItems : sellerGroups.values()) {
            Seller seller = groupItems.get(0).product().getSeller();
            SellerOrder sellerOrder = new SellerOrder();
            sellerOrder.setSeller(seller);
            sellerOrder.setSubOrderNumber(orderNumber + "-S" + shipmentSeq++);
            sellerOrder.setSellerNameSnapshot(seller.getShopName());
            sellerOrder.setSellerSlugSnapshot(seller.getSlug());
            sellerOrder.setStatus(initialOrderStatus);
            if (initialOrderStatus == OrderStatus.CONFIRMED) {
                sellerOrder.setConfirmedAt(Instant.now());
            }

            BigDecimal groupSubtotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            int groupUnits = 0;

            for (ValidatedLineItem line : groupItems) {
                Product product = line.product();
                OrderItem orderItem = new OrderItem();
                orderItem.setProduct(product);
                orderItem.setSeller(seller);
                orderItem.setSellerName(seller.getShopName());
                orderItem.setProductName(product.getName());
                orderItem.setProductSku(product.getSku());
                orderItem.setProductBrand(product.getBrand());
                orderItem.setProductImageUrl(product.getImageUrl());
                orderItem.setUnitPrice(line.unitPrice());
                orderItem.setQuantity(line.quantity());
                orderItem.setLineSubtotal(line.lineSubtotal());

                order.addItem(orderItem);
                sellerOrder.addItem(orderItem);
                groupSubtotal = groupSubtotal.add(line.lineSubtotal());
                groupUnits += line.quantity();
            }

            CommissionBreakdown commission = OrderFulfillmentSupport.calculateCommission(
                    groupSubtotal,
                    seller.getCommissionRate()
            );
            sellerOrder.setTotalUnits(groupUnits);
            sellerOrder.setSubtotalAmount(groupSubtotal);
            sellerOrder.setCommissionRate(commission.rate());
            sellerOrder.setCommissionAmount(commission.commissionAmount());
            sellerOrder.setNetSellerAmount(commission.netSellerAmount());

            order.addSellerOrder(sellerOrder);
            subtotalAmount = subtotalAmount.add(groupSubtotal);
            totalUnits += groupUnits;
        }

        order.setTotalUnits(totalUnits);
        order.setSubtotalAmount(subtotalAmount);
        order.setTotalAmount(subtotalAmount);

        productRepository.saveAll(lockedProducts);
        return orderRepository.save(order);
    }

    private record ValidatedLineItem(Product product, int quantity, BigDecimal unitPrice, BigDecimal lineSubtotal) {
    }

    /**
     * Retrieves a guest order only when both order number and customer email match.
     */
    public OrderResponse lookupGuestOrder(String orderNumber, String customerEmail) {
        if (orderNumber == null || orderNumber.isBlank() || customerEmail == null || customerEmail.isBlank()) {
            throw new BadRequestException("Both orderNumber and customerEmail are required.");
        }

        Order order = orderRepository
                .findByOrderNumberIgnoreCaseAndCustomerEmailIgnoreCase(
                        orderNumber.trim().toUpperCase(Locale.ROOT),
                        customerEmail.trim().toLowerCase(Locale.ROOT)
                )
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No order found matching order number and email."
                ));

        initializeOrderHierarchy(order);
        return OrderMapper.toResponse(order);
    }

    /**
     * Lists order summaries placed by the given authenticated customer (newest first).
     */
    public List<OrderSummaryResponse> getCustomerOrders(Long userId) {
        return orderRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .peek(order -> Hibernate.initialize(order.getSellerOrders()))
                .map(OrderMapper::toSummaryResponse)
                .toList();
    }

    /**
     * Retrieves full order details for an authenticated user, verifying ownership unless ADMIN.
     */
    public OrderResponse getOrderForAuthenticatedUser(String orderNumber, Long userId, boolean isAdmin) {
        if (orderNumber == null || orderNumber.isBlank()) {
            throw new BadRequestException("Order number is required.");
        }

        Order order = orderRepository
                .findByOrderNumberIgnoreCase(orderNumber.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));

        if (!isAdmin && (order.getUser() == null || !order.getUser().getId().equals(userId))) {
            throw new ForbiddenOperationException("You do not have permission to view this order.");
        }

        initializeOrderHierarchy(order);
        return OrderMapper.toResponse(order);
    }

    /**
     * Resolves GET /api/orders/{orderNumber} for either authenticated owners/admins or verified guests.
     */
    public OrderResponse getOrderByNumberAuthorized(
            String orderNumber,
            String emailParam,
            ShopSphereUserDetails principal
    ) {
        if (orderNumber == null || orderNumber.isBlank()) {
            throw new BadRequestException("Order number is required.");
        }

        if (principal == null) {
            if (emailParam == null || emailParam.isBlank()) {
                throw new BadRequestException(
                        "Customer email query parameter (?email=) is required for guest order lookup."
                );
            }
            return lookupGuestOrder(orderNumber, emailParam);
        }

        if (principal.getRole() == Role.ADMIN) {
            return getOrderForAuthenticatedUser(orderNumber, principal.getUserId(), true);
        }

        Order order = orderRepository
                .findByOrderNumberIgnoreCase(orderNumber.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));

        if (order.getUser() != null) {
            if (!order.getUser().getId().equals(principal.getUserId())) {
                throw new ForbiddenOperationException("You do not have permission to view this order.");
            }
            initializeOrderHierarchy(order);
            return OrderMapper.toResponse(order);
        }

        if (emailParam == null || emailParam.isBlank()) {
            throw new BadRequestException(
                    "Customer email query parameter (?email=) is required for guest order lookup."
            );
        }
        if (!order.getCustomerEmail().equalsIgnoreCase(emailParam.trim())) {
            throw new ResourceNotFoundException("No order found matching order number and email.");
        }
        initializeOrderHierarchy(order);
        return OrderMapper.toResponse(order);
    }

    /**
     * Admin order overview ordered newest first.
     */
    public List<OrderSummaryResponse> listOrderSummaries() {
        return orderRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))
                .stream()
                .peek(order -> Hibernate.initialize(order.getSellerOrders()))
                .map(OrderMapper::toSummaryResponse)
                .toList();
    }

    private static void initializeOrderHierarchy(Order order) {
        Hibernate.initialize(order.getItems());
        Hibernate.initialize(order.getSellerOrders());
        for (SellerOrder subOrder : order.getSellerOrders()) {
            Hibernate.initialize(subOrder.getItems());
        }
    }

    private static String normalizeOptionalKey(String key) {
        if (key == null) {
            return null;
        }
        String trimmed = key.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
