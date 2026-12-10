package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.dto.AdminOrderDetailResponse;
import com.ecommerce.dto.AdminOrderSummaryResponse;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.UpdateOrderStatusRequest;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.entity.ShippingAddress;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.ProductRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

class AdminOrderServiceTest {

    private OrderRepository orderRepository;
    private PaymentRepository paymentRepository;
    private ProductRepository productRepository;
    private PaymentAuditService paymentAuditService;
    private AdminOrderService adminOrderService;

    @BeforeEach
    void setUp() {
        orderRepository = mock(OrderRepository.class);
        paymentRepository = mock(PaymentRepository.class);
        productRepository = mock(ProductRepository.class);
        paymentAuditService = new PaymentAuditService(orderRepository, paymentRepository, productRepository);
        adminOrderService = new AdminOrderService(orderRepository, paymentAuditService, paymentRepository);
    }

    @Test
    @SuppressWarnings("unchecked")
    void getOrdersValidatesPagingAndSortAndMapsPagedAdminSummaries() {
        Order codOrder = sampleOrder("SHOP-2026-000010", OrderStatus.PLACED, PaymentMethod.COD, PaymentStatus.UNPAID, 2, 10);
        Pageable capturedPageable;

        when(orderRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(codOrder)));

        PagedResponse<AdminOrderSummaryResponse> page = adminOrderService.getOrders(
                "shop-2026",
                OrderStatus.PLACED,
                PaymentMethod.COD,
                PaymentStatus.UNPAID,
                "asc",
                1,
                15
        );

        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).orderNumber()).isEqualTo("SHOP-2026-000010");
        assertThat(page.content().get(0).customerEmail()).isEqualTo("ananya@example.com");
        assertThat(page.content().get(0).paymentMethod()).isEqualTo(PaymentMethod.COD);
        assertThat(page.content().get(0).paymentStatus()).isEqualTo(PaymentStatus.UNPAID);

        ArgumentCaptor<Specification<Order>> specCaptor = ArgumentCaptor.forClass(Specification.class);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(orderRepository).findAll(specCaptor.capture(), pageableCaptor.capture());
        capturedPageable = pageableCaptor.getValue();
        assertThat(capturedPageable.getPageNumber()).isEqualTo(1);
        assertThat(capturedPageable.getPageSize()).isEqualTo(15);
        assertThat(capturedPageable.getSort().getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.ASC);

        // Verify Criteria Specification builds search + status + paymentMethod (COD with null fallback) + paymentStatus predicates
        Root<Order> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Path<Object> orderNoPath = mock(Path.class);
        Path<Object> emailPath = mock(Path.class);
        Path<Object> statusPath = mock(Path.class);
        Path<Object> methodPath = mock(Path.class);
        Path<Object> payStatusPath = mock(Path.class);
        Expression<String> orderLowerExpr = mock(Expression.class);
        Expression<String> emailLowerExpr = mock(Expression.class);
        Predicate pred = mock(Predicate.class);

        when(root.get("orderNumber")).thenReturn(orderNoPath);
        when(root.get("customerEmail")).thenReturn(emailPath);
        when(root.get("status")).thenReturn(statusPath);
        when(root.get("paymentMethod")).thenReturn(methodPath);
        when(root.get("paymentStatus")).thenReturn(payStatusPath);
        when(cb.lower(any())).thenReturn(orderLowerExpr, emailLowerExpr);
        when(cb.like(any(Expression.class), any(String.class))).thenReturn(pred);
        when(cb.or(any(Predicate.class), any(Predicate.class))).thenReturn(pred);
        when(cb.equal(any(), any())).thenReturn(pred);
        when(cb.isNull(any())).thenReturn(pred);
        when(cb.and(any(Predicate[].class))).thenReturn(pred);

        specCaptor.getValue().toPredicate(root, query, cb);
        verify(cb).like(orderLowerExpr, "%shop-2026%");
        verify(cb).like(emailLowerExpr, "%shop-2026%");
        verify(cb).equal(statusPath, OrderStatus.PLACED);
        verify(cb).equal(methodPath, PaymentMethod.COD);
        verify(cb).isNull(methodPath);
        verify(cb).equal(payStatusPath, PaymentStatus.UNPAID);

        assertThatThrownBy(() -> adminOrderService.getOrders(null, null, null, null, "desc", -1, 10))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> adminOrderService.getOrders(null, null, null, null, "desc", 0, 51))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> adminOrderService.getOrders(null, null, null, null, "random", 0, 10))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void getOrderDetailsReturnsFullDetailsAndThrows404WhenMissing() {
        Order order = sampleOrder("SHOP-2026-000011", OrderStatus.PLACED, PaymentMethod.COD, PaymentStatus.UNPAID, 1, 5);
        when(orderRepository.findByOrderNumberIgnoreCase("SHOP-2026-000011")).thenReturn(Optional.of(order));
        when(orderRepository.findByOrderNumberIgnoreCase("SHOP-2026-999999")).thenReturn(Optional.empty());

        AdminOrderDetailResponse detail = adminOrderService.getOrderDetails(" shop-2026-000011 ");
        assertThat(detail.orderNumber()).isEqualTo("SHOP-2026-000011");
        assertThat(detail.guestOrder()).isTrue();
        assertThat(detail.allowedNextStatuses()).containsExactly(OrderStatus.CONFIRMED, OrderStatus.CANCELLED);

        assertThatThrownBy(() -> adminOrderService.getOrderDetails("SHOP-2026-999999"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void codLifecycleTransitionsPreserveUnpaidStatusThroughDelivered() {
        Order codOrder = sampleOrder("SHOP-2026-000012", OrderStatus.PLACED, PaymentMethod.COD, PaymentStatus.UNPAID, 2, 10);
        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000012")).thenReturn(Optional.of(codOrder));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminOrderDetailResponse confirmed = adminOrderService.updateOrderStatus("SHOP-2026-000012", OrderStatus.CONFIRMED);
        assertThat(confirmed.status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(confirmed.paymentStatus()).isEqualTo(PaymentStatus.UNPAID);

        AdminOrderDetailResponse shipped = adminOrderService.updateOrderStatus("SHOP-2026-000012", OrderStatus.SHIPPED);
        assertThat(shipped.status()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(shipped.paymentStatus()).isEqualTo(PaymentStatus.UNPAID);

        AdminOrderDetailResponse delivered = adminOrderService.updateOrderStatus("SHOP-2026-000012", OrderStatus.DELIVERED);
        assertThat(delivered.status()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(delivered.paymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        assertThat(delivered.paidAt()).isNull();
        assertThat(delivered.allowedNextStatuses()).isEmpty();
        verify(paymentRepository, never()).saveAll(any());
    }

    @Test
    void rejectsInvalidAndTerminalStatusTransitionsWithoutMutatingStockOrPayment() {
        Order pendingRzp = sampleOrder("SHOP-2026-000013", OrderStatus.PENDING_PAYMENT, PaymentMethod.RAZORPAY, PaymentStatus.PENDING, 1, 5);
        Order placedCod = sampleOrder("SHOP-2026-000014", OrderStatus.PLACED, PaymentMethod.COD, PaymentStatus.UNPAID, 1, 5);
        Order shippedPaid = sampleOrder("SHOP-2026-000015", OrderStatus.SHIPPED, PaymentMethod.RAZORPAY, PaymentStatus.PAID, 1, 5);
        Order deliveredCod = sampleOrder("SHOP-2026-000016", OrderStatus.DELIVERED, PaymentMethod.COD, PaymentStatus.UNPAID, 1, 5);

        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000013")).thenReturn(Optional.of(pendingRzp));
        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000014")).thenReturn(Optional.of(placedCod));
        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000015")).thenReturn(Optional.of(shippedPaid));
        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000016")).thenReturn(Optional.of(deliveredCod));

        assertThatThrownBy(() -> adminOrderService.updateOrderStatus("SHOP-2026-000013", OrderStatus.CONFIRMED))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Invalid order status transition");
        assertThatThrownBy(() -> adminOrderService.updateOrderStatus("SHOP-2026-000014", OrderStatus.DELIVERED))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> adminOrderService.updateOrderStatus("SHOP-2026-000014", OrderStatus.PLACED))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("already in status");
        assertThatThrownBy(() -> adminOrderService.updateOrderStatus("SHOP-2026-000015", OrderStatus.CANCELLED))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> adminOrderService.updateOrderStatus("SHOP-2026-000015", OrderStatus.CONFIRMED))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> adminOrderService.updateOrderStatus("SHOP-2026-000016", OrderStatus.CANCELLED))
                .isInstanceOf(BadRequestException.class);

        verify(productRepository, never()).saveAll(any());
        verify(orderRepository, never()).save(any());
    }

    @Test
    void cancellingOrderRestoresStockExactlyOnceAndPreservesPaidAndUnpaidPaymentRecords() {
        Product product = product(8L, 10);
        Order codOrder = sampleOrderWithProduct("SHOP-2026-000017", OrderStatus.PLACED, PaymentMethod.COD, PaymentStatus.UNPAID, 3, product);

        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000017")).thenReturn(Optional.of(codOrder));
        when(productRepository.findAllByIdInForUpdate(List.of(8L))).thenReturn(List.of(product));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminOrderDetailResponse cancelled = adminOrderService.updateOrderStatus("SHOP-2026-000017", OrderStatus.CANCELLED);

        assertThat(cancelled.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(cancelled.paymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        assertThat(product.getStockQuantity()).isEqualTo(13);
        verify(productRepository, times(1)).saveAll(List.of(product));

        // Second cancellation request must reject cleanly without double stock restoration
        assertThatThrownBy(() -> adminOrderService.updateOrderStatus("SHOP-2026-000017", OrderStatus.CANCELLED))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("already in status CANCELLED");
        assertThat(product.getStockQuantity()).isEqualTo(13);
        verify(productRepository, times(1)).saveAll(any());

        // Cancelling a PAID Razorpay order restores stock while preserving PAID status and paidAt
        Product rzpProduct = product(9L, 4);
        Instant paidTimestamp = Instant.parse("2026-12-03T10:00:00Z");
        Order paidOrder = sampleOrderWithProduct("SHOP-2026-000018", OrderStatus.CONFIRMED, PaymentMethod.RAZORPAY, PaymentStatus.PAID, 2, rzpProduct);
        paidOrder.setPaidAt(paidTimestamp);

        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000018")).thenReturn(Optional.of(paidOrder));
        when(productRepository.findAllByIdInForUpdate(List.of(9L))).thenReturn(List.of(rzpProduct));

        AdminOrderDetailResponse cancelledPaid = adminOrderService.updateOrderStatus("SHOP-2026-000018", OrderStatus.CANCELLED);
        assertThat(cancelledPaid.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(cancelledPaid.paymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(cancelledPaid.paidAt()).isEqualTo(paidTimestamp);
        assertThat(rzpProduct.getStockQuantity()).isEqualTo(6);
    }

    @Test
    void adminCanManageIndividualSellerShipmentsAndFlagsPaidPartialCancellationForRefundReview() {
        Seller directSeller = new Seller();
        directSeller.setId(1L);
        directSeller.setShopName(Seller.HOUSE_SELLER_NAME);
        directSeller.setSlug(Seller.HOUSE_SELLER_SLUG);
        directSeller.setHouseSeller(true);

        Seller vendor = new Seller();
        vendor.setId(2L);
        vendor.setShopName("Kovai Naturals");
        vendor.setSlug("kovai-naturals");
        vendor.setHouseSeller(false);

        Product pDirect = product(10L, 10);
        pDirect.setSeller(directSeller);
        Product pVendor = product(11L, 10);
        pVendor.setSeller(vendor);

        SellerOrder s1 = new SellerOrder();
        s1.setId(1L);
        s1.setSubOrderNumber("SHOP-2026-000800-S1");
        s1.setSeller(directSeller);
        s1.setSellerNameSnapshot("ShopSphere Direct");
        s1.setSellerSlugSnapshot("shopsphere-direct");
        s1.setStatus(OrderStatus.CONFIRMED);
        s1.setTotalUnits(1);
        s1.setSubtotalAmount(new BigDecimal("14999.00"));
        s1.setNetSellerAmount(new BigDecimal("14999.00"));
        OrderItem item1 = new OrderItem();
        item1.setProduct(pDirect);
        item1.setSeller(directSeller);
        item1.setSellerName("ShopSphere Direct");
        item1.setProductName("Direct Item");
        item1.setProductSku("DIR-10");
        item1.setProductBrand("ShopSphere");
        item1.setUnitPrice(new BigDecimal("14999.00"));
        item1.setQuantity(1);
        item1.setLineSubtotal(new BigDecimal("14999.00"));
        s1.addItem(item1);

        SellerOrder s2 = new SellerOrder();
        s2.setId(2L);
        s2.setSubOrderNumber("SHOP-2026-000800-S2");
        s2.setSeller(vendor);
        s2.setSellerNameSnapshot("Kovai Naturals");
        s2.setSellerSlugSnapshot("kovai-naturals");
        s2.setStatus(OrderStatus.CONFIRMED);
        s2.setTotalUnits(2);
        s2.setSubtotalAmount(new BigDecimal("29998.00"));
        s2.setNetSellerAmount(new BigDecimal("29998.00"));
        OrderItem item2 = new OrderItem();
        item2.setProduct(pVendor);
        item2.setSeller(vendor);
        item2.setSellerName("Kovai Naturals");
        item2.setProductName("Vendor Item");
        item2.setProductSku("VND-11");
        item2.setProductBrand("Kovai");
        item2.setUnitPrice(new BigDecimal("14999.00"));
        item2.setQuantity(2);
        item2.setLineSubtotal(new BigDecimal("29998.00"));
        s2.addItem(item2);

        Order splitPaidOrder = sampleOrderWithProduct("SHOP-2026-000800", OrderStatus.CONFIRMED, PaymentMethod.RAZORPAY, PaymentStatus.PAID, 1, pDirect);
        splitPaidOrder.getItems().clear();
        splitPaidOrder.addSellerOrder(s1);
        splitPaidOrder.addSellerOrder(s2);
        splitPaidOrder.addItem(item1);
        splitPaidOrder.addItem(item2);

        Payment paidPayment = new Payment();
        paidPayment.setId(91L);
        paidPayment.setOrder(splitPaidOrder);
        paidPayment.setStatus(PaymentStatus.PAID);

        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000800")).thenReturn(Optional.of(splitPaidOrder));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.findByOrderIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(paidPayment));
        when(productRepository.findAllByIdInForUpdate(List.of(11L))).thenReturn(List.of(pVendor));

        // Admin ships ShopSphere Direct shipment; parent status remains CONFIRMED while s2 is CONFIRMED
        AdminOrderDetailResponse afterShip = adminOrderService.updateSellerOrderStatus(
                "SHOP-2026-000800",
                "SHOP-2026-000800-S1",
                new UpdateOrderStatusRequest(OrderStatus.SHIPPED, "BLUEDART-1", "BlueDart", null)
        );
        assertThat(afterShip.status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(afterShip.sellerOrders().get(0).status()).isEqualTo(OrderStatus.SHIPPED);

        // Admin cancels paid vendor shipment s2 -> restores only pVendor stock & flags manualReviewRequired (does NOT settle refund)
        AdminOrderDetailResponse afterCancelS2 = adminOrderService.updateSellerOrderStatus(
                "SHOP-2026-000800",
                "SHOP-2026-000800-S2",
                new UpdateOrderStatusRequest(OrderStatus.CANCELLED, null, null, "Vendor requested cancel")
        );
        assertThat(afterCancelS2.status()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(afterCancelS2.paymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(afterCancelS2.manualReviewRequired()).isTrue();
        assertThat(pVendor.getStockQuantity()).isEqualTo(12);
        assertThat(pDirect.getStockQuantity()).isEqualTo(10);
        assertThat(paidPayment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(paidPayment.getManualReviewRequired()).isTrue();
    }

    private static Product product(Long id, int stock) {
        Product p = new Product();
        p.setId(id);
        p.setName("Product " + id);
        p.setSku("SKU-" + id);
        p.setBrand("Brand");
        p.setCategory("Audio");
        p.setPrice(new BigDecimal("14999.00"));
        p.setStockQuantity(stock);
        p.setActive(true);
        return p;
    }

    private static Order sampleOrder(
            String orderNumber,
            OrderStatus status,
            PaymentMethod method,
            PaymentStatus paymentStatus,
            int qty,
            int productStock
    ) {
        return sampleOrderWithProduct(orderNumber, status, method, paymentStatus, qty, product(8L, productStock));
    }

    private static Order sampleOrderWithProduct(
            String orderNumber,
            OrderStatus status,
            PaymentMethod method,
            PaymentStatus paymentStatus,
            int qty,
            Product product
    ) {
        Order order = new Order();
        order.setId(1L);
        order.setOrderNumber(orderNumber);
        order.setCustomerName("Ananya Iyer");
        order.setCustomerEmail("ananya@example.com");
        order.setCustomerPhone("9876543210");
        ShippingAddress address = new ShippingAddress();
        address.setAddressLine1("12 Residency Road");
        address.setCity("Bengaluru");
        address.setState("Karnataka");
        address.setPostalCode("560025");
        address.setCountry("India");
        order.setShippingAddress(address);
        order.setStatus(status);
        order.setPaymentMethod(method);
        order.setPaymentStatus(paymentStatus);
        BigDecimal total = product.getPrice().multiply(BigDecimal.valueOf(qty));
        order.setTotalUnits(qty);
        order.setSubtotalAmount(total);
        order.setTotalAmount(total);

        OrderItem item = new OrderItem();
        item.setId(1L);
        item.setProduct(product);
        item.setProductName(product.getName());
        item.setProductSku(product.getSku());
        item.setProductBrand(product.getBrand());
        item.setUnitPrice(product.getPrice());
        item.setQuantity(qty);
        item.setLineSubtotal(total);
        order.addItem(item);
        return order;
    }
}
