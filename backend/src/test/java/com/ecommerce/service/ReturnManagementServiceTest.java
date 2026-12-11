package com.ecommerce.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Product;
import com.ecommerce.dto.CreateReturnRequest;
import com.ecommerce.entity.ReturnReason;
import com.ecommerce.entity.ReturnRequest;
import com.ecommerce.entity.ReturnStatus;
import com.ecommerce.entity.ReturnPolicy;
import com.ecommerce.entity.ReturnPolicyScope;
import com.ecommerce.entity.User;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.repository.CodCollectionRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.ReturnPolicyRepository;
import com.ecommerce.repository.ReturnRequestEventRepository;
import com.ecommerce.repository.ReturnRequestRepository;
import com.ecommerce.repository.SellerOrderRepository;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.repository.UserRepository;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.security.access.AccessDeniedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReturnManagementServiceTest {
    @Mock ReturnRequestRepository requests;
    @Mock ReturnPolicyRepository policies;
    @Mock ReturnRequestEventRepository events;
    @Mock SellerOrderRepository sellerOrders;
    @Mock SellerRepository sellers;
    @Mock UserRepository users;
    @Mock CodCollectionRepository codCollections;
    @Mock ProductRepository products;

    private ReturnManagementService service;
    private SellerOrder shipment;
    private Product product;
    private ReturnPolicy categoryPolicy;
    private User customer;

    @BeforeEach
    void setUp() {
        service = new ReturnManagementService(requests, policies, events, sellerOrders, sellers, users,
                codCollections, products, 7);
        customer = new User();
        customer.setId(5L);
        product = new Product();
        product.setId(12L);
        product.setCategory("Home & Kitchen");
        OrderItem item = new OrderItem();
        item.setProduct(product);
        shipment = new SellerOrder();
        shipment.setId(25L);
        shipment.setSubOrderNumber("ORD-1-S1");
        shipment.setSellerNameSnapshot("North Shop");
        shipment.setStatus(OrderStatus.DELIVERED);
        shipment.setDeliveredAt(Instant.now());
        shipment.setSubtotalAmount(new BigDecimal("75.00"));
        Order parent = new Order();
        parent.setUser(customer);
        parent.setPaymentMethod(PaymentMethod.RAZORPAY);
        parent.setPaymentStatus(PaymentStatus.PAID);
        shipment.setParentOrder(parent);
        shipment.setItems(List.of(item));
        org.mockito.Mockito.lenient().when(sellerOrders.findByParentOrderUserIdAndStatus(5L, OrderStatus.DELIVERED))
                .thenReturn(List.of(shipment));
        org.mockito.Mockito.lenient().when(requests.existsBySellerOrderIdAndStatusIn(org.mockito.ArgumentMatchers.eq(25L),
                org.mockito.ArgumentMatchers.anyCollection())).thenReturn(false);
        org.mockito.Mockito.lenient().when(users.findById(5L)).thenReturn(Optional.of(customer));
        org.mockito.Mockito.lenient().when(policies.findByScopeKey("PRODUCT:12")).thenReturn(Optional.empty());
        org.mockito.Mockito.lenient().when(policies.findByScopeKey("CATEGORY:home & kitchen")).thenReturn(Optional.empty());
        categoryPolicy = new ReturnPolicy(ReturnPolicyScope.GLOBAL, null, null, false, true,
                "Sealed, unused condition", null, Instant.now());
        org.mockito.Mockito.lenient().when(policies.findByScopeKey("GLOBAL")).thenReturn(Optional.of(categoryPolicy));
    }

    @Test
    void eligibleShipmentsExcludesProductsBlockedByEffectiveReturnPolicy() {
        assertEquals(List.of(), service.eligibleShipments(5L));

        categoryPolicy.update(true, true, "Sealed, unused condition", null, Instant.now());

        assertEquals(1, service.eligibleShipments(5L).size());
    }

    @Test
    void customerCanRequestAndCancelAnEligibleReturnButCannotRequestAnotherCustomersShipment() {
        categoryPolicy.update(true, true, "Sealed, unused condition", null, Instant.now());
        when(sellerOrders.findByIdForReturnUpdate(25L)).thenReturn(Optional.of(shipment));
        AtomicReference<ReturnRequest> savedRequest = new AtomicReference<>();
        org.mockito.Mockito.doAnswer(invocation -> {
            ReturnRequest saved = invocation.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(saved, "id", 81L);
            savedRequest.set(saved);
            return saved;
        }).when(requests).save(org.mockito.ArgumentMatchers.any(ReturnRequest.class));
        when(requests.findByIdForUpdate(81L)).thenAnswer(invocation -> Optional.ofNullable(savedRequest.get()));

        var created = service.request(5L,
                new CreateReturnRequest(25L, ReturnReason.DAMAGED, "Item arrived damaged"));
        assertEquals(ReturnStatus.REQUESTED, created.status());

        var cancelled = service.cancel(81L, 5L);
        assertEquals(ReturnStatus.CANCELLED, cancelled.status());

        User otherCustomer = new User();
        otherCustomer.setId(6L);
        shipment.getParentOrder().setUser(otherCustomer);
        assertThrows(AccessDeniedException.class, () -> service.request(5L,
                new CreateReturnRequest(25L, ReturnReason.DAMAGED, "Item arrived damaged")));
    }

    @Test
    void returnCreationSerializesOnSellerShipment() throws Exception {
        assertEquals(LockModeType.PESSIMISTIC_WRITE,
                SellerOrderRepository.class.getMethod("findByIdForReturnUpdate", Long.class)
                        .getAnnotation(org.springframework.data.jpa.repository.Lock.class).value());
    }

    @Test
    void eligibleShipmentsRequireCollectedCodAndCannotBeFutureDated() {
        categoryPolicy.update(true, true, "Sealed, unused condition", null, Instant.now());
        Order parent = shipment.getParentOrder();
        parent.setPaymentMethod(PaymentMethod.COD);
        when(codCollections.existsBySellerOrderId(25L)).thenReturn(false, true);

        assertEquals(List.of(), service.eligibleShipments(5L));
        assertEquals(1, service.eligibleShipments(5L).size());

        shipment.setDeliveredAt(Instant.now().plusSeconds(86_400));
        assertEquals(List.of(), service.eligibleShipments(5L));
    }
}
