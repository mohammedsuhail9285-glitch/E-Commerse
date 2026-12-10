package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.dto.CreateOrderRequest;
import com.ecommerce.dto.OrderItemRequest;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.ShippingAddressRequest;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductApprovalStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerApprovalStatus;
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
import com.ecommerce.service.OrderService.OrderPlacementResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OrderServiceTest {

    private OrderRepository orderRepository;
    private PaymentRepository paymentRepository;
    private ProductRepository productRepository;
    private OrderNumberGenerator orderNumberGenerator;
    private OrderService orderService;

    @BeforeEach
    void setUp() {
        orderRepository = mock(OrderRepository.class);
        paymentRepository = mock(PaymentRepository.class);
        productRepository = mock(ProductRepository.class);
        orderNumberGenerator = mock(OrderNumberGenerator.class);
        orderService = new OrderService(orderRepository, paymentRepository, productRepository, orderNumberGenerator);
    }

    @Test
    void placeOrderLocksProductsInAscendingIdOrderComputesTotalsAndPreservesSnapshots() {
        Product p5 = product(5L, "Nike Pegasus 41", "FTW-NIK-41", "Nike", new BigDecimal("11895.00"), 10, true);
        Product p2 = product(2L, "Keychron K2 Pro", "ELC-KEY-K2", "Keychron", new BigDecimal("8999.00"), 6, true);

        // Request passes unsorted & duplicate productIds (5, 2, 5)
        CreateOrderRequest request = new CreateOrderRequest(
                "idem-100",
                " Aarav Sharma ",
                "AARAV@Example.com",
                "+91 9876543210",
                sampleAddress(),
                List.of(
                        new OrderItemRequest(5L, 1),
                        new OrderItemRequest(2L, 2),
                        new OrderItemRequest(5L, 1)
                )
        );

        when(orderRepository.findByIdempotencyKey("idem-100")).thenReturn(Optional.empty());
        when(productRepository.findAllByIdInForUpdate(List.of(2L, 5L))).thenReturn(List.of(p2, p5));
        when(orderNumberGenerator.nextOrderNumber()).thenReturn("SHOP-2026-000001");
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order saved = invocation.getArgument(0);
            saved.setId(11L);
            saved.setCreatedAt(Instant.now());
            saved.setUpdatedAt(Instant.now());
            return saved;
        });

        OrderPlacementResult result = orderService.placeOrder(request);
        OrderResponse response = result.order();

        assertThat(result.created()).isTrue();
        assertThat(response.orderNumber()).isEqualTo("SHOP-2026-000001");
        assertThat(response.status()).isEqualTo(OrderStatus.PLACED);
        assertThat(response.paymentMethod()).isEqualTo(PaymentMethod.COD);
        assertThat(response.paymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        assertThat(response.paidAt()).isNull();
        assertThat(response.customerEmail()).isEqualTo("aarav@example.com");
        assertThat(response.totalUnits()).isEqualTo(4);
        // 2 * 8999.00 + 2 * 11895.00 = 17998.00 + 23790.00 = 41788.00
        assertThat(response.subtotalAmount()).isEqualByComparingTo("41788.00");
        assertThat(response.totalAmount()).isEqualByComparingTo("41788.00");
        assertThat(p2.getStockQuantity()).isEqualTo(4);
        assertThat(p5.getStockQuantity()).isEqualTo(8);

        // Verify sorted IDs passed to pessimistic lock query & single COD Payment ledger entry
        verify(productRepository).findAllByIdInForUpdate(List.of(2L, 5L));

        ArgumentCaptor<Payment> paymentCaptor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, times(1)).save(paymentCaptor.capture());
        Payment codPayment = paymentCaptor.getValue();
        assertThat(codPayment.getProvider()).isEqualTo("CASH_ON_DELIVERY");
        assertThat(codPayment.getPaymentMethod()).isEqualTo(PaymentMethod.COD);
        assertThat(codPayment.getStatus()).isEqualTo(PaymentStatus.UNPAID);
        assertThat(codPayment.getRazorpayOrderId()).isNull();
        assertThat(codPayment.getAmountInr()).isEqualByComparingTo("41788.00");
        assertThat(codPayment.getAmountPaise()).isEqualTo(4178800L);

        // Simulate later product price/name mutation & deactivation -> historical snapshot stays unchanged
        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(orderCaptor.capture());
        Order persisted = orderCaptor.getValue();
        p2.setName("Keychron K2 Renamed");
        p2.setPrice(new BigDecimal("19999.00"));
        p2.setActive(false);

        OrderResponse historical = OrderMapper.toResponse(persisted);
        assertThat(historical.items().get(0).productName()).isEqualTo("Keychron K2 Pro");
        assertThat(historical.items().get(0).unitPrice()).isEqualByComparingTo("8999.00");
        assertThat(historical.totalAmount()).isEqualByComparingTo("41788.00");
    }

    @Test
    void placeOrderRollsBackAndDoesNotPersistWhenAnyItemHasInsufficientStock() {
        Product p1 = product(1L, "Headphones", "AUD-01", "Sony", new BigDecimal("26990.00"), 10, true);
        Product p2 = product(2L, "Speaker", "AUD-02", "Marshall", new BigDecimal("14999.00"), 1, true);

        CreateOrderRequest request = new CreateOrderRequest(
                "idem-insufficient",
                "Diya Nair",
                "diya@example.com",
                "9876543210",
                sampleAddress(),
                List.of(new OrderItemRequest(1L, 2), new OrderItemRequest(2L, 3))
        );

        when(orderRepository.findByIdempotencyKey("idem-insufficient")).thenReturn(Optional.empty());
        when(productRepository.findAllByIdInForUpdate(List.of(1L, 2L))).thenReturn(List.of(p1, p2));
        when(orderNumberGenerator.nextOrderNumber()).thenReturn("SHOP-2026-000002");

        assertThatThrownBy(() -> orderService.placeOrder(request))
                .isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("Speaker")
                .hasMessageContaining("Available: 1, requested: 3");

        verify(orderRepository, never()).save(any());
        verify(productRepository, never()).saveAll(anyCollection());
    }

    @Test
    void placeOrderRejectsMissingOrInactiveProducts() {
        CreateOrderRequest missingRequest = new CreateOrderRequest(
                null,
                "Diya Nair",
                "diya@example.com",
                "9876543210",
                sampleAddress(),
                List.of(new OrderItemRequest(99L, 1))
        );
        when(productRepository.findAllByIdInForUpdate(List.of(99L))).thenReturn(List.of());

        assertThatThrownBy(() -> orderService.placeOrder(missingRequest))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99");

        Product inactive = product(4L, "Discontinued Watch", "WRB-04", "Brand", new BigDecimal("5000.00"), 5, false);
        CreateOrderRequest inactiveRequest = new CreateOrderRequest(
                null,
                "Diya Nair",
                "diya@example.com",
                "9876543210",
                sampleAddress(),
                List.of(new OrderItemRequest(4L, 1))
        );
        when(productRepository.findAllByIdInForUpdate(List.of(4L))).thenReturn(List.of(inactive));

        assertThatThrownBy(() -> orderService.placeOrder(inactiveRequest))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("inactive");

        Product pendingReview = product(5L, "Pending Shirt", "APP-05", "LocalBrand", new BigDecimal("899.00"), 5, true);
        pendingReview.setApprovalStatus(ProductApprovalStatus.PENDING_REVIEW);
        when(productRepository.findAllByIdInForUpdate(List.of(5L))).thenReturn(List.of(pendingReview));
        CreateOrderRequest pendingRequest = new CreateOrderRequest(
                null,
                "Diya Nair",
                "diya@example.com",
                "9876543210",
                sampleAddress(),
                List.of(new OrderItemRequest(5L, 1))
        );
        assertThatThrownBy(() -> orderService.placeOrder(pendingRequest))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("not approved");

        Product suspendedSellerProduct = product(6L, "Suspended Seller Bag", "BAG-06", "Kovai", new BigDecimal("1499.00"), 5, true);
        suspendedSellerProduct.getSeller().setApprovalStatus(SellerApprovalStatus.SUSPENDED);
        suspendedSellerProduct.getSeller().setActive(false);
        when(productRepository.findAllByIdInForUpdate(List.of(6L))).thenReturn(List.of(suspendedSellerProduct));
        CreateOrderRequest suspendedRequest = new CreateOrderRequest(
                null,
                "Diya Nair",
                "diya@example.com",
                "9876543210",
                sampleAddress(),
                List.of(new OrderItemRequest(6L, 1))
        );
        assertThatThrownBy(() -> orderService.placeOrder(suspendedRequest))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("unavailable");

        verify(orderRepository, never()).save(any());
    }

    @Test
    void placeOrderReplaysExistingOrderForDuplicateIdempotencyKey() {
        Order existing = new Order();
        existing.setId(50L);
        existing.setOrderNumber("SHOP-2026-000050");
        existing.setIdempotencyKey("idem-dup-1");
        existing.setCustomerName("Rohan Mehta");
        existing.setCustomerEmail("rohan@example.com");
        existing.setCustomerPhone("9876543210");
        existing.setTotalUnits(1);
        existing.setSubtotalAmount(new BigDecimal("14999.00"));
        existing.setTotalAmount(new BigDecimal("14999.00"));
        existing.setStatus(OrderStatus.PLACED);
        existing.setPaymentMethod(PaymentMethod.COD);
        existing.setPaymentStatus(PaymentStatus.UNPAID);

        when(orderRepository.findByIdempotencyKey("idem-dup-1")).thenReturn(Optional.of(existing));

        CreateOrderRequest replayRequest = new CreateOrderRequest(
                "idem-dup-1",
                "Rohan Mehta",
                "ROHAN@example.com",
                "9876543210",
                sampleAddress(),
                List.of(new OrderItemRequest(1L, 1))
        );

        OrderPlacementResult result = orderService.placeOrder(replayRequest);
        assertThat(result.created()).isFalse();
        assertThat(result.order().orderNumber()).isEqualTo("SHOP-2026-000050");
        assertThat(result.order().paymentMethod()).isEqualTo(PaymentMethod.COD);
        assertThat(result.order().paymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        verify(productRepository, never()).findAllByIdInForUpdate(anyCollection());
        verify(paymentRepository, never()).save(any());

        CreateOrderRequest differentEmailRequest = new CreateOrderRequest(
                "idem-dup-1",
                "Other Person",
                "other@example.com",
                "9876543210",
                sampleAddress(),
                List.of(new OrderItemRequest(1L, 1))
        );
        assertThatThrownBy(() -> orderService.placeOrder(differentEmailRequest))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void lookupGuestOrderRequiresMatchingOrderNumberAndEmail() {
        Order saved = new Order();
        saved.setId(1L);
        saved.setOrderNumber("SHOP-2026-000001");
        saved.setCustomerName("Ananya Iyer");
        saved.setCustomerEmail("ananya@example.com");
        saved.setCustomerPhone("9876543210");
        saved.setTotalUnits(2);
        saved.setSubtotalAmount(new BigDecimal("29998.00"));
        saved.setTotalAmount(new BigDecimal("29998.00"));
        saved.setStatus(OrderStatus.PLACED);

        when(orderRepository.findByOrderNumberIgnoreCaseAndCustomerEmailIgnoreCase("SHOP-2026-000001", "ananya@example.com"))
                .thenReturn(Optional.of(saved));
        when(orderRepository.findByOrderNumberIgnoreCaseAndCustomerEmailIgnoreCase("SHOP-2026-000001", "wrong@example.com"))
                .thenReturn(Optional.empty());

        OrderResponse found = orderService.lookupGuestOrder(" shop-2026-000001 ", "Ananya@Example.com ");
        assertThat(found.orderNumber()).isEqualTo("SHOP-2026-000001");

        assertThatThrownBy(() -> orderService.lookupGuestOrder("SHOP-2026-000001", "wrong@example.com"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void authenticatedOrderOwnershipPreventsCrossCustomerAccessWhileAllowingAdmin() {
        User alice = userAccount(10L, "alice@example.com", Role.CUSTOMER);
        User bob = userAccount(20L, "bob@example.com", Role.CUSTOMER);
        User admin = userAccount(1L, "admin@example.com", Role.ADMIN);

        Product p1 = product(1L, "Headphones", "AUD-01", "Sony", new BigDecimal("26990.00"), 10, true);
        when(orderRepository.findByIdempotencyKey("auth-order-1")).thenReturn(Optional.empty());
        when(productRepository.findAllByIdInForUpdate(List.of(1L))).thenReturn(List.of(p1));
        when(orderNumberGenerator.nextOrderNumber()).thenReturn("SHOP-2026-000777");
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order saved = invocation.getArgument(0);
            saved.setId(77L);
            return saved;
        });

        CreateOrderRequest request = new CreateOrderRequest(
                "auth-order-1",
                "Alice",
                "alice@example.com",
                "+91 9876543210",
                sampleAddress(),
                List.of(new OrderItemRequest(1L, 1))
        );
        orderService.placeOrder(request, alice);

        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(captor.capture());
        Order aliceOrder = captor.getValue();
        assertThat(aliceOrder.getUser()).isEqualTo(alice);
        assertThat(aliceOrder.getPaymentMethod()).isEqualTo(PaymentMethod.COD);
        assertThat(aliceOrder.getPaymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        assertThat(aliceOrder.getStatus()).isEqualTo(OrderStatus.PLACED);

        when(orderRepository.findByUserIdOrderByCreatedAtDesc(10L)).thenReturn(List.of(aliceOrder));
        when(orderRepository.findByOrderNumberIgnoreCase("SHOP-2026-000777"))
                .thenReturn(Optional.of(aliceOrder));

        assertThat(orderService.getCustomerOrders(10L)).hasSize(1);
        assertThat(orderService.getOrderForAuthenticatedUser("SHOP-2026-000777", 10L, false).orderNumber())
                .isEqualTo("SHOP-2026-000777");
        assertThat(orderService.getOrderByNumberAuthorized("SHOP-2026-000777", null, new ShopSphereUserDetails(admin)).orderNumber())
                .isEqualTo("SHOP-2026-000777");

        assertThatThrownBy(() -> orderService.getOrderForAuthenticatedUser("SHOP-2026-000777", 20L, false))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> orderService.getOrderByNumberAuthorized("SHOP-2026-000777", null, new ShopSphereUserDetails(bob)))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void placeOrderSplitsMultiSellerCartIntoSellerOrdersAndSnapshotsCommissions() {
        Seller directSeller = new Seller();
        directSeller.setId(1L);
        directSeller.setShopName(Seller.HOUSE_SELLER_NAME);
        directSeller.setSlug(Seller.HOUSE_SELLER_SLUG);
        directSeller.setHouseSeller(true);
        directSeller.setApprovalStatus(SellerApprovalStatus.APPROVED);
        directSeller.setActive(true);
        directSeller.setCommissionRate(BigDecimal.ZERO);

        Seller artisanSeller = new Seller();
        artisanSeller.setId(2L);
        artisanSeller.setShopName("Pollachi Naturals");
        artisanSeller.setSlug("pollachi-naturals");
        artisanSeller.setHouseSeller(false);
        artisanSeller.setApprovalStatus(SellerApprovalStatus.APPROVED);
        artisanSeller.setActive(true);
        artisanSeller.setCommissionRate(new BigDecimal("10.00"));

        Product p1 = product(1L, "House Adapter", "HSE-1", "ShopSphere", new BigDecimal("500.00"), 10, true);
        p1.setSeller(directSeller);
        Product p2 = product(2L, "Pollachi Honey", "POL-2", "Pollachi", new BigDecimal("300.00"), 10, true);
        p2.setSeller(artisanSeller);

        CreateOrderRequest request = new CreateOrderRequest(
                "idem-split-200",
                "Divya Menon",
                "divya@example.com",
                "+91 9876543210",
                sampleAddress(),
                List.of(new OrderItemRequest(1L, 1), new OrderItemRequest(2L, 2)),
                PaymentMethod.COD
        );

        when(orderRepository.findByIdempotencyKey("idem-split-200")).thenReturn(Optional.empty());
        when(orderNumberGenerator.nextOrderNumber()).thenReturn("SHOP-2026-000900");
        when(productRepository.findAllByIdInForUpdate(List.of(1L, 2L))).thenReturn(List.of(p1, p2));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderPlacementResult placement = orderService.placeOrder(request);
        OrderResponse response = placement.order();

        assertThat(placement.created()).isTrue();
        assertThat(response.totalAmount()).isEqualByComparingTo("1100.00");
        assertThat(response.sellerOrders()).hasSize(2);
        assertThat(response.fulfillmentSummary()).contains("2 seller shipments");
        assertThat(response.sellerOrders().get(0).subOrderNumber()).isEqualTo("SHOP-2026-000900-S1");
        assertThat(response.sellerOrders().get(0).sellerName()).isEqualTo("ShopSphere Direct");
        assertThat(response.sellerOrders().get(0).subtotalAmount()).isEqualByComparingTo("500.00");
        assertThat(response.sellerOrders().get(1).subOrderNumber()).isEqualTo("SHOP-2026-000900-S2");
        assertThat(response.sellerOrders().get(1).sellerName()).isEqualTo("Pollachi Naturals");
        assertThat(response.sellerOrders().get(1).subtotalAmount()).isEqualByComparingTo("600.00");

        ArgumentCaptor<Order> savedCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getSellerOrders().get(1).getCommissionAmount()).isEqualByComparingTo("60.00");
        assertThat(savedCaptor.getValue().getSellerOrders().get(1).getNetSellerAmount()).isEqualByComparingTo("540.00");
    }

    @Test
    void placeOrderRejectsRazorpayPaymentMethodWithoutLockingStock() {
        CreateOrderRequest razorpayOrderRequest = new CreateOrderRequest(
                "idem-rzp-direct",
                "Aarav Sharma",
                "aarav@example.com",
                "+91 9876543210",
                sampleAddress(),
                List.of(new OrderItemRequest(1L, 1)),
                PaymentMethod.RAZORPAY
        );

        assertThatThrownBy(() -> orderService.placeOrder(razorpayOrderRequest))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("/api/payments/create-order");

        verify(productRepository, never()).findAllByIdInForUpdate(anyCollection());
        verify(orderRepository, never()).save(any());
        verify(paymentRepository, never()).save(any());
    }

    private static User userAccount(Long id, String email, Role role) {
        User u = new User();
        u.setId(id);
        u.setFullName("User " + id);
        u.setEmail(email);
        u.setPasswordHash("hashed");
        u.setRole(role);
        u.setActive(true);
        return u;
    }

    private static ShippingAddressRequest sampleAddress() {
        return new ShippingAddressRequest(
                "42 MG Road",
                "Indiranagar",
                "Bengaluru",
                "Karnataka",
                "560038",
                "India"
        );
    }

    private static Product product(
            Long id,
            String name,
            String sku,
            String brand,
            BigDecimal price,
            int stock,
            boolean active
    ) {
        Seller seller = new Seller();
        seller.setId(1L);
        seller.setShopName(Seller.HOUSE_SELLER_NAME);
        seller.setSlug(Seller.HOUSE_SELLER_SLUG);
        seller.setHouseSeller(true);
        seller.setApprovalStatus(SellerApprovalStatus.APPROVED);
        seller.setActive(true);

        Product p = new Product();
        p.setId(id);
        p.setSeller(seller);
        p.setName(name);
        p.setDescription("Description");
        p.setPrice(price);
        p.setCategory("General");
        p.setBrand(brand);
        p.setSku(sku);
        p.setImageUrl("https://example.com/" + id + ".jpg");
        p.setStockQuantity(stock);
        p.setActive(active);
        p.setApprovalStatus(ProductApprovalStatus.APPROVED);
        return p;
    }
}
