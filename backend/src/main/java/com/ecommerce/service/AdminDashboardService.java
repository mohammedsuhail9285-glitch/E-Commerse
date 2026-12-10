package com.ecommerce.service;

import com.ecommerce.dto.AdminDashboardStatsResponse;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.CodCollectionRepository;
import com.ecommerce.repository.OrderRepository.OrderStatusCountProjection;
import com.ecommerce.repository.OrderRepository.PaymentMethodCountProjection;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aggregates store KPIs and order metrics directly via PostgreSQL queries
 * without loading full order lists into application memory.
 */
@Service
@Transactional(readOnly = true)
public class AdminDashboardService {

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final CodCollectionRepository codCollectionRepository;

    public AdminDashboardService(
            OrderRepository orderRepository,
            UserRepository userRepository,
            ProductRepository productRepository
    ) {
        this(orderRepository, userRepository, productRepository, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public AdminDashboardService(
            OrderRepository orderRepository,
            UserRepository userRepository,
            ProductRepository productRepository,
            CodCollectionRepository codCollectionRepository
    ) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.codCollectionRepository = codCollectionRepository;
    }

    /**
     * Computes summary statistics across orders, paid revenue, registered customers, and products.
     * Unpaid COD orders, failed/pending online attempts, and cancelled orders never count toward revenue.
     */
    public AdminDashboardStatsResponse getDashboardStats() {
        Map<OrderStatus, Long> statusCounts = new EnumMap<>(OrderStatus.class);
        for (OrderStatus status : OrderStatus.values()) {
            statusCounts.put(status, 0L);
        }

        long totalOrders = 0L;
        for (OrderStatusCountProjection projection : orderRepository.countOrdersGroupedByStatus()) {
            if (projection.getStatus() != null) {
                statusCounts.put(projection.getStatus(), projection.getTotal());
                totalOrders += projection.getTotal();
            }
        }

        long codOrders = 0L;
        long razorpayOrders = 0L;
        for (PaymentMethodCountProjection projection : orderRepository.countOrdersGroupedByPaymentMethod()) {
            if (projection.getPaymentMethod() == PaymentMethod.RAZORPAY) {
                razorpayOrders += projection.getTotal();
            } else {
                codOrders += projection.getTotal();
            }
        }

        BigDecimal rawRevenue = orderRepository.sumPaidOrderRevenue();
        if (codCollectionRepository != null) {
            rawRevenue = (rawRevenue != null ? rawRevenue : BigDecimal.ZERO)
                    .add(codCollectionRepository.sumCollectedAmount());
        }
        BigDecimal totalRevenue = (rawRevenue != null ? rawRevenue : BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        long totalCustomers = userRepository.countByRole(Role.CUSTOMER);
        long totalProducts = productRepository.count();
        long activeProducts = productRepository.countByActiveTrue();
        long paidOrders = orderRepository.countByPaymentStatus(PaymentStatus.PAID);
        long unpaidOrders = orderRepository.countByPaymentStatus(PaymentStatus.UNPAID);
        long partiallyPaidOrders = orderRepository.countByPaymentStatus(PaymentStatus.PARTIALLY_PAID);

        long pendingPaymentOrders = statusCounts.get(OrderStatus.PENDING_PAYMENT);
        long placedOrders = statusCounts.get(OrderStatus.PLACED);
        long confirmedOrders = statusCounts.get(OrderStatus.CONFIRMED);
        long processingOrders = statusCounts.get(OrderStatus.PROCESSING);
        long shippedOrders = statusCounts.get(OrderStatus.SHIPPED);
        long deliveredOrders = statusCounts.get(OrderStatus.DELIVERED);
        long cancelledOrders = statusCounts.get(OrderStatus.CANCELLED);

        return new AdminDashboardStatsResponse(
                totalOrders,
                totalRevenue,
                totalCustomers,
                totalProducts,
                activeProducts,
                pendingPaymentOrders + placedOrders,
                pendingPaymentOrders,
                placedOrders,
                confirmedOrders,
                processingOrders,
                shippedOrders,
                deliveredOrders,
                cancelledOrders,
                codOrders,
                razorpayOrders,
                paidOrders,
                unpaidOrders,
                partiallyPaidOrders
        );
    }
}
