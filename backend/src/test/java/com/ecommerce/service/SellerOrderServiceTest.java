package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.SellerOrderPayloads.SellerOrderDashboardStatsResponse;
import com.ecommerce.dto.SellerOrderPayloads.SellerOrderDetailResponse;
import com.ecommerce.dto.SellerOrderPayloads.SellerOrderSummaryResponse;
import com.ecommerce.dto.UpdateOrderStatusRequest;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.entity.ShippingAddress;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.SellerOrderRepository;
import com.ecommerce.repository.SellerOrderRepository.SellerOrderStatusCountProjection;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

class SellerOrderServiceTest {

    private SellerOrderRepository sellerOrderRepository;
    private OrderRepository orderRepository;
    private ProductRepository productRepository;
    private PaymentRepository paymentRepository;
    private SellerAccountService sellerAccountService;
    private PaymentAuditService paymentAuditService;
    private SellerOrderService sellerOrderService;

    @BeforeEach
    void setUp() {
        sellerOrderRepository = mock(SellerOrderRepository.class);
        orderRepository = mock(OrderRepository.class);
        productRepository = mock(ProductRepository.class);
        paymentRepository = mock(PaymentRepository.class);
        sellerAccountService = mock(SellerAccountService.class);
        paymentAuditService = new PaymentAuditService(orderRepository, paymentRepository, productRepository);
        sellerOrderService = new SellerOrderService(
                sellerOrderRepository,
                orderRepository,
                sellerAccountService,
                paymentAuditService
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void getSellerOrdersAndDetailsOmitCustomerEmailAndProtectCrossSellerIdor() {
        Seller pollachiSeller = seller(20L, 200L, "Pollachi Naturals", SellerApprovalStatus.APPROVED, true);
        when(sellerAccountService.requireReadableSeller(200L)).thenReturn(pollachiSeller);

        Product myProduct = product(50L, pollachiSeller, "Wood Pressed Oil", 10);
        SellerOrder mySubOrder = sellerOrder(1L, "SHOP-2026-000501-S1", OrderStatus.PLACED, pollachiSeller, myProduct, 2);
        Order parent = parentOrder("SHOP-2026-000501", OrderStatus.PLACED, PaymentMethod.COD, PaymentStatus.UNPAID, List.of(mySubOrder));

        when(sellerOrderRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(mySubOrder)));
        when(sellerOrderRepository.findBySubOrderNumberIgnoreCaseAndSellerId("SHOP-2026-000501-S1", 20L))
                .thenReturn(Optional.of(mySubOrder));
        when(sellerOrderRepository.findBySubOrderNumberIgnoreCaseAndSellerId("SHOP-2026-000501-S2", 20L))
                .thenReturn(Optional.empty());

        PagedResponse<SellerOrderSummaryResponse> page = sellerOrderService.getSellerOrders(
                200L, null, null, null, null, "desc", 0, 15
        );
        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).subOrderNumber()).isEqualTo("SHOP-2026-000501-S1");
        assertThat(page.content().get(0).customerName()).isEqualTo("Meera Nair");

        SellerOrderDetailResponse detail = sellerOrderService.getSellerOrderDetails(200L, "shop-2026-000501-s1");
        assertThat(detail.subOrderNumber()).isEqualTo("SHOP-2026-000501-S1");
        assertThat(detail.parentOrderNumber()).isEqualTo(parent.getOrderNumber());
        assertThat(detail.customerPhone()).isEqualTo("+91 9876543210");
        assertThat(detail.shippingAddress().city()).isEqualTo("Coimbatore");
        assertThat(detail.cancellable()).isTrue();
        assertThat(detail.allowedNextStatuses()).containsExactlyInAnyOrder(OrderStatus.CONFIRMED, OrderStatus.CANCELLED);

        // Customer email must not exist on SellerOrderSummaryResponse or SellerOrderDetailResponse
        assertThat(SellerOrderSummaryResponse.class.getRecordComponents())
                .extracting(c -> c.getName())
                .doesNotContain("customerEmail", "email");
        assertThat(SellerOrderDetailResponse.class.getRecordComponents())
                .extracting(c -> c.getName())
                .doesNotContain("customerEmail", "email");

        // Cross-seller IDOR blocked
        assertThatThrownBy(() -> sellerOrderService.getSellerOrderDetails(200L, "SHOP-2026-000501-S2"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void sellerCanCancelOwnUnpaidCodShipmentAndRestoreOnlyItsStockWhileSiblingRemainsActive() {
        Seller sellerA = seller(10L, 100L, "Shop A", SellerApprovalStatus.APPROVED, true);
        Seller sellerB = seller(20L, 200L, "Shop B", SellerApprovalStatus.APPROVED, true);
        when(sellerAccountService.requireOperationalSeller(100L)).thenReturn(sellerA);

        Product prodA = product(5L, sellerA, "Item A", 8);
        Product prodB = product(6L, sellerB, "Item B", 12);

        SellerOrder subA = sellerOrder(1L, "SHOP-2026-000600-S1", OrderStatus.PLACED, sellerA, prodA, 3);
        SellerOrder subB = sellerOrder(2L, "SHOP-2026-000600-S2", OrderStatus.SHIPPED, sellerB, prodB, 2);
        Order parent = parentOrder("SHOP-2026-000600", OrderStatus.PLACED, PaymentMethod.COD, PaymentStatus.UNPAID, List.of(subA, subB));

        when(sellerOrderRepository.findBySubOrderNumberIgnoreCaseAndSellerId("SHOP-2026-000600-S1", 10L))
                .thenReturn(Optional.of(subA));
        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000600"))
                .thenReturn(Optional.of(parent));
        when(productRepository.findAllByIdInForUpdate(List.of(5L))).thenReturn(List.of(prodA));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        SellerOrderDetailResponse cancelled = sellerOrderService.updateSellerOrderStatus(
                100L,
                "SHOP-2026-000600-S1",
                new UpdateOrderStatusRequest(OrderStatus.CANCELLED, null, null, "Out of harvest stock")
        );

        assertThat(cancelled.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(cancelled.cancellationReason()).isEqualTo("Out of harvest stock");
        assertThat(prodA.getStockQuantity()).isEqualTo(11);
        assertThat(prodB.getStockQuantity()).isEqualTo(12);
        assertThat(subB.getStatus()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(parent.getStatus()).isEqualTo(OrderStatus.SHIPPED);
    }

    @Test
    void sellerCannotCancelPaidRazorpayShipmentAndPendingPaymentIsHiddenAndBlocked() {
        Seller sellerA = seller(10L, 100L, "Shop A", SellerApprovalStatus.APPROVED, true);
        when(sellerAccountService.requireOperationalSeller(100L)).thenReturn(sellerA);
        when(sellerAccountService.requireReadableSeller(100L)).thenReturn(sellerA);

        Product prodA = product(5L, sellerA, "Item A", 10);
        SellerOrder paidSub = sellerOrder(1L, "SHOP-2026-000700-S1", OrderStatus.CONFIRMED, sellerA, prodA, 1);
        Order paidParent = parentOrder("SHOP-2026-000700", OrderStatus.CONFIRMED, PaymentMethod.RAZORPAY, PaymentStatus.PAID, List.of(paidSub));

        when(sellerOrderRepository.findBySubOrderNumberIgnoreCaseAndSellerId("SHOP-2026-000700-S1", 10L))
                .thenReturn(Optional.of(paidSub));
        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000700"))
                .thenReturn(Optional.of(paidParent));

        SellerOrderDetailResponse paidDetail = sellerOrderService.getSellerOrderDetails(100L, "SHOP-2026-000700-S1");
        assertThat(paidDetail.cancellable()).isFalse();
        assertThat(paidDetail.allowedNextStatuses()).doesNotContain(OrderStatus.CANCELLED);

        assertThatThrownBy(() -> sellerOrderService.updateSellerOrderStatus(
                100L,
                "SHOP-2026-000700-S1",
                new UpdateOrderStatusRequest(OrderStatus.CANCELLED)
        )).isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("Paid orders cannot be cancelled directly by sellers");
        verify(productRepository, never()).findAllByIdInForUpdate(any());

        // PENDING_PAYMENT Razorpay draft must remain hidden & unmodifiable
        SellerOrder draftSub = sellerOrder(2L, "SHOP-2026-000701-S1", OrderStatus.PENDING_PAYMENT, sellerA, prodA, 1);
        parentOrder("SHOP-2026-000701", OrderStatus.PENDING_PAYMENT, PaymentMethod.RAZORPAY, PaymentStatus.PENDING, List.of(draftSub));
        when(sellerOrderRepository.findBySubOrderNumberIgnoreCaseAndSellerId("SHOP-2026-000701-S1", 10L))
                .thenReturn(Optional.of(draftSub));

        assertThatThrownBy(() -> sellerOrderService.getSellerOrderDetails(100L, "SHOP-2026-000701-S1"))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> sellerOrderService.getSellerOrders(100L, null, OrderStatus.PENDING_PAYMENT, null, null, "desc", 0, 10))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void sellerDashboardOrderStatsAggregatesOperationalCountsAndPaidRevenue() {
        Seller sellerA = seller(10L, 100L, "Shop A", SellerApprovalStatus.APPROVED, true);
        when(sellerAccountService.requireReadableSeller(100L)).thenReturn(sellerA);

        SellerOrderStatusCountProjection placed = mockProjection(OrderStatus.PLACED, 2L);
        SellerOrderStatusCountProjection shipped = mockProjection(OrderStatus.SHIPPED, 3L);
        SellerOrderStatusCountProjection delivered = mockProjection(OrderStatus.DELIVERED, 5L);
        when(sellerOrderRepository.countOperationalOrdersByStatus(10L))
                .thenReturn(List.of(placed, shipped, delivered));
        when(sellerOrderRepository.sumPaidGrossRevenueBySellerId(10L, PaymentStatus.PAID))
                .thenReturn(new BigDecimal("10000.00"));
        when(sellerOrderRepository.sumPaidNetEarningsBySellerId(10L, PaymentStatus.PAID))
                .thenReturn(new BigDecimal("9500.00"));

        SellerOrderDashboardStatsResponse stats = sellerOrderService.getSellerOrderDashboardStats(100L);
        assertThat(stats.totalOrders()).isEqualTo(10L);
        assertThat(stats.actionableOrders()).isEqualTo(2L);
        assertThat(stats.shippedOrders()).isEqualTo(3L);
        assertThat(stats.deliveredOrders()).isEqualTo(5L);
        assertThat(stats.paidGrossRevenue()).isEqualByComparingTo("10000.00");
        assertThat(stats.paidNetEarnings()).isEqualByComparingTo("9500.00");
    }

    private static SellerOrderStatusCountProjection mockProjection(OrderStatus status, long total) {
        return new SellerOrderStatusCountProjection() {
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

    private static Seller seller(Long id, Long userId, String shopName, SellerApprovalStatus status, boolean active) {
        User user = new User();
        user.setId(userId);
        user.setActive(true);
        Seller s = new Seller();
        s.setId(id);
        s.setUser(user);
        s.setShopName(shopName);
        s.setSlug(shopName.toLowerCase().replace(" ", "-"));
        s.setApprovalStatus(status);
        s.setActive(active);
        s.setCommissionRate(new BigDecimal("5.00"));
        return s;
    }

    private static Product product(Long id, Seller seller, String name, int stock) {
        Product p = new Product();
        p.setId(id);
        p.setSeller(seller);
        p.setName(name);
        p.setSku("SKU-" + id);
        p.setBrand("Brand");
        p.setPrice(new BigDecimal("500.00"));
        p.setStockQuantity(stock);
        p.setActive(true);
        return p;
    }

    private static SellerOrder sellerOrder(
            Long id,
            String subNo,
            OrderStatus status,
            Seller seller,
            Product product,
            int qty
    ) {
        SellerOrder so = new SellerOrder();
        so.setId(id);
        so.setSubOrderNumber(subNo);
        so.setSeller(seller);
        so.setSellerNameSnapshot(seller.getShopName());
        so.setSellerSlugSnapshot(seller.getSlug());
        so.setStatus(status);
        BigDecimal subtotal = product.getPrice().multiply(BigDecimal.valueOf(qty));
        so.setTotalUnits(qty);
        so.setSubtotalAmount(subtotal);
        so.setCommissionRate(new BigDecimal("5.00"));
        so.setCommissionAmount(subtotal.multiply(new BigDecimal("0.05")));
        so.setNetSellerAmount(subtotal.subtract(so.getCommissionAmount()));
        so.setCreatedAt(Instant.now());
        so.setUpdatedAt(Instant.now());

        OrderItem item = new OrderItem();
        item.setId(id * 10);
        item.setProduct(product);
        item.setSeller(seller);
        item.setSellerName(seller.getShopName());
        item.setProductName(product.getName());
        item.setProductSku(product.getSku());
        item.setProductBrand(product.getBrand());
        item.setUnitPrice(product.getPrice());
        item.setQuantity(qty);
        item.setLineSubtotal(subtotal);
        so.addItem(item);
        return so;
    }

    private static Order parentOrder(
            String orderNumber,
            OrderStatus status,
            PaymentMethod method,
            PaymentStatus paymentStatus,
            List<SellerOrder> subOrders
    ) {
        Order order = new Order();
        order.setId(1L);
        order.setOrderNumber(orderNumber);
        order.setCustomerName("Meera Nair");
        order.setCustomerEmail("secret-meera@example.com");
        order.setCustomerPhone("+91 9876543210");
        ShippingAddress address = new ShippingAddress();
        address.setAddressLine1("10 Race Course Road");
        address.setCity("Coimbatore");
        address.setState("Tamil Nadu");
        address.setPostalCode("641018");
        address.setCountry("India");
        order.setShippingAddress(address);
        order.setStatus(status);
        order.setPaymentMethod(method);
        order.setPaymentStatus(paymentStatus);
        BigDecimal total = BigDecimal.ZERO;
        int units = 0;
        for (SellerOrder so : subOrders) {
            order.addSellerOrder(so);
            for (OrderItem item : so.getItems()) {
                order.addItem(item);
            }
            total = total.add(so.getSubtotalAmount());
            units += so.getTotalUnits();
        }
        order.setTotalUnits(units);
        order.setSubtotalAmount(total);
        order.setTotalAmount(total);
        order.setCreatedAt(Instant.now());
        order.setUpdatedAt(Instant.now());
        return order;
    }
}
