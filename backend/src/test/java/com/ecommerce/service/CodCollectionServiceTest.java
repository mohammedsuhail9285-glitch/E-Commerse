package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.entity.CodCollection;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.CodCollectionRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class CodCollectionServiceTest {

    private OrderRepository orderRepository;
    private CodCollectionRepository codCollectionRepository;
    private PaymentRepository paymentRepository;
    private CodCollectionService service;
    private Order order;
    private SellerOrder shipmentOne;
    private SellerOrder shipmentTwo;
    private Payment codPayment;
    private User admin;

    @BeforeEach
    void setUp() {
        orderRepository = mock(OrderRepository.class);
        codCollectionRepository = mock(CodCollectionRepository.class);
        paymentRepository = mock(PaymentRepository.class);
        service = new CodCollectionService(orderRepository, codCollectionRepository, paymentRepository);

        order = new Order();
        order.setId(10L);
        order.setOrderNumber("SHOP-2026-000010");
        order.setPaymentMethod(PaymentMethod.COD);
        order.setPaymentStatus(PaymentStatus.UNPAID);
        order.setTotalAmount(new BigDecimal("30.00"));

        shipmentOne = shipment(101L, "SHOP-2026-000010-S1", "10.00");
        shipmentTwo = shipment(102L, "SHOP-2026-000010-S2", "20.00");
        order.addSellerOrder(shipmentOne);
        order.addSellerOrder(shipmentTwo);

        codPayment = new Payment();
        codPayment.setId(201L);
        codPayment.setOrder(order);
        codPayment.setPaymentMethod(PaymentMethod.COD);
        codPayment.setAmountInr(new BigDecimal("30.00"));
        codPayment.setAmountPaise(3000L);
        codPayment.setStatus(PaymentStatus.UNPAID);

        admin = new User();
        admin.setRole(Role.ADMIN);
        admin.setFullName("Audit Admin");

        when(orderRepository.findByOrderNumberForUpdate("SHOP-2026-000010")).thenReturn(Optional.of(order));
        when(paymentRepository.findByOrderIdOrderByCreatedAtDesc(10L)).thenReturn(List.of(codPayment));
        when(codCollectionRepository.saveAndFlush(any(CodCollection.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void recordsPerShipmentAndDerivesPartialThenFullyPaidState() {
        CodCollection first = service.recordCollection(
                order.getOrderNumber(), shipmentOne.getSubOrderNumber(), new BigDecimal("10.00"), admin
        );

        assertThat(first.getCollectedBy()).isSameAs(admin);
        assertThat(first.getAmount()).isEqualByComparingTo("10.00");
        assertThat(first.getCollectedAt()).isNotNull();
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.PARTIALLY_PAID);
        assertThat(codPayment.getStatus()).isEqualTo(PaymentStatus.PARTIALLY_PAID);
        assertThat(order.getPaidAt()).isNull();

        service.recordCollection(
                order.getOrderNumber(), shipmentTwo.getSubOrderNumber(), new BigDecimal("20.00"), admin
        );

        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(codPayment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(order.getPaidAt()).isNotNull();
        verify(codCollectionRepository, org.mockito.Mockito.times(2)).saveAndFlush(any(CodCollection.class));
    }

    @Test
    void rejectsUnauthenticatedAndNonAdminActorsWithoutSaving() {
        assertThatThrownBy(() -> service.recordCollection(order.getOrderNumber(), shipmentOne.getSubOrderNumber(),
                new BigDecimal("10.00"), null)).isInstanceOf(ForbiddenOperationException.class);

        User seller = new User();
        seller.setRole(Role.SELLER);
        assertThatThrownBy(() -> service.recordCollection(order.getOrderNumber(), shipmentOne.getSubOrderNumber(),
                new BigDecimal("10.00"), seller)).isInstanceOf(ForbiddenOperationException.class);
        verify(codCollectionRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsWrongPaymentMethodAndAlreadyPaidOrder() {
        order.setPaymentMethod(PaymentMethod.RAZORPAY);
        assertThatThrownBy(() -> service.recordCollection(order.getOrderNumber(), shipmentOne.getSubOrderNumber(),
                new BigDecimal("10.00"), admin)).isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Cash on Delivery");

        order.setPaymentMethod(PaymentMethod.COD);
        order.setPaymentStatus(PaymentStatus.PAID);
        assertThatThrownBy(() -> service.recordCollection(order.getOrderNumber(), shipmentOne.getSubOrderNumber(),
                new BigDecimal("10.00"), admin)).isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void rejectsInvalidAmountsDuplicateCollectionAndWrongShipmentParent() {
        assertThatThrownBy(() -> service.recordCollection(order.getOrderNumber(), shipmentOne.getSubOrderNumber(),
                BigDecimal.ZERO, admin)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.recordCollection(order.getOrderNumber(), shipmentOne.getSubOrderNumber(),
                new BigDecimal("9.99"), admin)).isInstanceOf(BadRequestException.class)
                .hasMessageContaining("shipment payable amount");
        assertThatThrownBy(() -> service.recordCollection(order.getOrderNumber(), shipmentOne.getSubOrderNumber(),
                new BigDecimal("10.001"), admin)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.recordCollection(order.getOrderNumber(), "OTHER-ORDER-S1",
                new BigDecimal("10.00"), admin)).isInstanceOf(ResourceNotFoundException.class);

        shipmentOne.setCodCollection(new CodCollection(shipmentOne, new BigDecimal("10.00"),
                java.time.Instant.now(), admin));
        assertThatThrownBy(() -> service.recordCollection(order.getOrderNumber(), shipmentOne.getSubOrderNumber(),
                new BigDecimal("10.00"), admin)).isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void rejectsCollectionBeforeShipmentIsDispatchedAndConvertsUniqueConstraintRaceToDuplicate() {
        shipmentOne.setStatus(OrderStatus.PROCESSING);
        assertThatThrownBy(() -> service.recordCollection(order.getOrderNumber(), shipmentOne.getSubOrderNumber(),
                new BigDecimal("10.00"), admin)).isInstanceOf(BadRequestException.class)
                .hasMessageContaining("shipped or delivered");

        shipmentOne.setStatus(OrderStatus.SHIPPED);
        when(codCollectionRepository.saveAndFlush(any(CodCollection.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate shipment key"));
        assertThatThrownBy(() -> service.recordCollection(order.getOrderNumber(), shipmentOne.getSubOrderNumber(),
                new BigDecimal("10.00"), admin)).isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void recalculatesPartiallyPaidOrderAfterAnUnpaidShipmentIsCancelled() {
        CodCollection collected = new CodCollection(shipmentOne, new BigDecimal("10.00"),
                java.time.Instant.now(), admin);
        shipmentOne.setCodCollection(collected);
        shipmentTwo.setStatus(OrderStatus.CANCELLED);
        order.setPaymentStatus(PaymentStatus.PARTIALLY_PAID);
        codPayment.setStatus(PaymentStatus.PARTIALLY_PAID);

        service.recalculateParentPaymentStatus(order);

        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(codPayment.getStatus()).isEqualTo(PaymentStatus.PAID);
    }

    @Test
    void collectedShipmentCannotBeCancelledWithoutRefundSupport() {
        shipmentOne.setCodCollection(new CodCollection(shipmentOne, new BigDecimal("10.00"),
                java.time.Instant.now(), admin));

        assertThatThrownBy(() -> service.ensureNotCollected(shipmentOne))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("cannot be cancelled without a refund process");
    }

    private static SellerOrder shipment(Long id, String number, String amount) {
        SellerOrder shipment = new SellerOrder();
        shipment.setId(id);
        shipment.setSubOrderNumber(number);
        shipment.setSubtotalAmount(new BigDecimal(amount));
        shipment.setStatus(OrderStatus.SHIPPED);
        return shipment;
    }
}
