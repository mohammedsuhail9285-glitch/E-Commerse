package com.ecommerce.service;

import com.ecommerce.dto.CreateOrderRequest;
import com.ecommerce.dto.OrderItemRequest;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.OrderSummaryResponse;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Product;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.InsufficientStockException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.ProductRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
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
    private final ProductRepository productRepository;
    private final OrderNumberGenerator orderNumberGenerator;

    public OrderService(
            OrderRepository orderRepository,
            ProductRepository productRepository,
            OrderNumberGenerator orderNumberGenerator
    ) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.orderNumberGenerator = orderNumberGenerator;
    }

    /**
     * Wraps an order creation result so callers can distinguish fresh creation vs idempotent replay.
     */
    public record OrderPlacementResult(OrderResponse order, boolean created) {
    }

    /**
     * Validates stock with pessimistic row locks, recalculates authoritative INR prices from
     * PostgreSQL, decrements stock, and persists the order + item snapshots atomically.
     */
    @Transactional
    public OrderPlacementResult placeOrder(CreateOrderRequest request) {
        String normalizedEmail = request.customerEmail().trim().toLowerCase(Locale.ROOT);
        String idempotencyKey = normalizeOptionalKey(request.idempotencyKey());

        if (idempotencyKey != null) {
            Optional<Order> existing = orderRepository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                Order existingOrder = existing.get();
                if (!existingOrder.getCustomerEmail().equalsIgnoreCase(normalizedEmail)) {
                    throw new DuplicateResourceException(
                            "Idempotency key has already been used for a different order."
                    );
                }
                return new OrderPlacementResult(OrderMapper.toResponse(existingOrder), false);
            }
        }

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
        order.setOrderNumber(orderNumberGenerator.nextOrderNumber());
        order.setIdempotencyKey(idempotencyKey);
        order.setCustomerName(request.customerName().trim());
        order.setCustomerEmail(normalizedEmail);
        order.setCustomerPhone(request.customerPhone().trim());
        order.setShippingAddress(OrderMapper.toEmbeddedAddress(request.shippingAddress()));
        order.setStatus(OrderStatus.PLACED);

        BigDecimal subtotalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        int totalUnits = 0;

        for (Long productId : sortedIds) {
            Product product = productMap.get(productId);
            int requestedQty = requestedQuantities.get(productId);

            if (!Boolean.TRUE.equals(product.getActive())) {
                throw new BadRequestException(
                        "Product '" + product.getName() + "' is inactive and cannot be ordered."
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

            OrderItem orderItem = new OrderItem();
            orderItem.setProduct(product);
            orderItem.setProductName(product.getName());
            orderItem.setProductSku(product.getSku());
            orderItem.setProductBrand(product.getBrand());
            orderItem.setProductImageUrl(product.getImageUrl());
            orderItem.setUnitPrice(unitPrice);
            orderItem.setQuantity(requestedQty);
            orderItem.setLineSubtotal(lineSubtotal);

            order.addItem(orderItem);
            subtotalAmount = subtotalAmount.add(lineSubtotal);
            totalUnits += requestedQty;
        }

        order.setTotalUnits(totalUnits);
        order.setSubtotalAmount(subtotalAmount);
        order.setTotalAmount(subtotalAmount);

        productRepository.saveAll(lockedProducts);
        Order savedOrder = orderRepository.save(order);
        return new OrderPlacementResult(OrderMapper.toResponse(savedOrder), true);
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

        return OrderMapper.toResponse(order);
    }

    /**
     * Development/admin helper reserved for guarded listing endpoints; disabled in public guest mode.
     */
    public List<OrderSummaryResponse> listOrderSummaries() {
        return orderRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))
                .stream()
                .map(OrderMapper::toSummaryResponse)
                .toList();
    }

    private static String normalizeOptionalKey(String key) {
        if (key == null) {
            return null;
        }
        String trimmed = key.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
