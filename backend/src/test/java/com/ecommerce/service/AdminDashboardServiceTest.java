package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AdminDashboardServiceTest {

    private OrderRepository orderRepository;
    private UserRepository userRepository;
    private ProductRepository productRepository;
    private CodCollectionRepository codCollectionRepository;
    private AdminDashboardService adminDashboardService;

    @BeforeEach
    void setUp() {
        orderRepository = mock(OrderRepository.class);
        userRepository = mock(UserRepository.class);
        productRepository = mock(ProductRepository.class);
        codCollectionRepository = mock(CodCollectionRepository.class);
        adminDashboardService = new AdminDashboardService(
                orderRepository, userRepository, productRepository, codCollectionRepository
        );
    }

    @Test
    void getDashboardStatsAggregatesDatabaseCountsAndPaidRevenueWithoutLoadingOrders() {
        when(orderRepository.countOrdersGroupedByStatus()).thenReturn(List.of(
                statusProjection(OrderStatus.PENDING_PAYMENT, 2L),
                statusProjection(OrderStatus.PLACED, 4L),
                statusProjection(OrderStatus.CONFIRMED, 3L),
                statusProjection(OrderStatus.PROCESSING, 1L),
                statusProjection(OrderStatus.SHIPPED, 2L),
                statusProjection(OrderStatus.DELIVERED, 5L),
                statusProjection(OrderStatus.CANCELLED, 1L)
        ));
        when(orderRepository.countOrdersGroupedByPaymentMethod()).thenReturn(List.of(
                methodProjection(PaymentMethod.COD, 9L),
                methodProjection(null, 1L),
                methodProjection(PaymentMethod.RAZORPAY, 8L)
        ));
        when(orderRepository.sumPaidOrderRevenue()).thenReturn(new BigDecimal("149995.50"));
        when(codCollectionRepository.sumCollectedAmount()).thenReturn(new BigDecimal("20.00"));
        when(userRepository.countByRole(Role.CUSTOMER)).thenReturn(14L);
        when(productRepository.count()).thenReturn(22L);
        when(productRepository.countByActiveTrue()).thenReturn(19L);
        when(orderRepository.countByPaymentStatus(PaymentStatus.PAID)).thenReturn(8L);
        when(orderRepository.countByPaymentStatus(PaymentStatus.UNPAID)).thenReturn(7L);
        when(orderRepository.countByPaymentStatus(PaymentStatus.PARTIALLY_PAID)).thenReturn(2L);

        AdminDashboardStatsResponse stats = adminDashboardService.getDashboardStats();

        assertThat(stats.totalOrders()).isEqualTo(18L);
        assertThat(stats.totalRevenue()).isEqualByComparingTo("150015.50");
        assertThat(stats.totalCustomers()).isEqualTo(14L);
        assertThat(stats.totalProducts()).isEqualTo(22L);
        assertThat(stats.activeProducts()).isEqualTo(19L);
        assertThat(stats.pendingPaymentOrders()).isEqualTo(2L);
        assertThat(stats.placedOrders()).isEqualTo(4L);
        assertThat(stats.pendingOrders()).isEqualTo(6L);
        assertThat(stats.confirmedOrders()).isEqualTo(3L);
        assertThat(stats.processingOrders()).isEqualTo(1L);
        assertThat(stats.shippedOrders()).isEqualTo(2L);
        assertThat(stats.deliveredOrders()).isEqualTo(5L);
        assertThat(stats.cancelledOrders()).isEqualTo(1L);
        assertThat(stats.codOrders()).isEqualTo(10L);
        assertThat(stats.razorpayOrders()).isEqualTo(8L);
        assertThat(stats.paidOrders()).isEqualTo(8L);
        assertThat(stats.unpaidOrders()).isEqualTo(7L);
        assertThat(stats.partiallyPaidOrders()).isEqualTo(2L);

        verify(orderRepository, never()).findAll();
        verify(orderRepository).sumPaidOrderRevenue();
        verify(orderRepository).countOrdersGroupedByStatus();
        verify(orderRepository).countOrdersGroupedByPaymentMethod();
        verify(codCollectionRepository).sumCollectedAmount();
    }

    @Test
    void getDashboardStatsHandlesEmptyDatabaseCleanly() {
        when(orderRepository.countOrdersGroupedByStatus()).thenReturn(List.of());
        when(orderRepository.countOrdersGroupedByPaymentMethod()).thenReturn(List.of());
        when(orderRepository.sumPaidOrderRevenue()).thenReturn(null);
        when(codCollectionRepository.sumCollectedAmount()).thenReturn(BigDecimal.ZERO);
        when(userRepository.countByRole(Role.CUSTOMER)).thenReturn(0L);
        when(productRepository.count()).thenReturn(0L);
        when(productRepository.countByActiveTrue()).thenReturn(0L);
        when(orderRepository.countByPaymentStatus(PaymentStatus.PAID)).thenReturn(0L);
        when(orderRepository.countByPaymentStatus(PaymentStatus.UNPAID)).thenReturn(0L);
        when(orderRepository.countByPaymentStatus(PaymentStatus.PARTIALLY_PAID)).thenReturn(0L);

        AdminDashboardStatsResponse stats = adminDashboardService.getDashboardStats();

        assertThat(stats.totalOrders()).isZero();
        assertThat(stats.totalRevenue()).isEqualByComparingTo("0.00");
        assertThat(stats.pendingOrders()).isZero();
        assertThat(stats.codOrders()).isZero();
        assertThat(stats.razorpayOrders()).isZero();
    }

    private static OrderStatusCountProjection statusProjection(OrderStatus status, long total) {
        return new OrderStatusCountProjection() {
            @Override
            public OrderStatus getStatus() {
                return status;
            }

            @Override
            public long getTotal() {
                return total;
            }
        };
    }

    private static PaymentMethodCountProjection methodProjection(PaymentMethod method, long total) {
        return new PaymentMethodCountProjection() {
            @Override
            public PaymentMethod getPaymentMethod() {
                return method;
            }

            @Override
            public long getTotal() {
                return total;
            }
        };
    }
}
