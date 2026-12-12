package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.entity.ShippingAddress;
import com.ecommerce.entity.User;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.testsupport.LocalPostgresPhase7aSupport;
import java.math.BigDecimal;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@EnabledIfEnvironmentVariable(named = "PHASE7A_POSTGRES_TESTS", matches = "true")
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.seed.enabled=false",
        "app.orders.sequence-init=true",
        "app.security.admin-init=false",
        "app.payments.expiration-job-enabled=false"
})
class PostgresCodPartialCollectionInitializerTest {

    @DynamicPropertySource
    static void configureDedicatedPostgres(DynamicPropertyRegistry registry) {
        LocalPostgresPhase7aSupport.resetDedicatedTestSchema();
        registry.add("spring.datasource.url", LocalPostgresPhase7aSupport::requiredUrl);
        registry.add("spring.datasource.username", LocalPostgresPhase7aSupport::requiredUsername);
        registry.add("spring.datasource.password", LocalPostgresPhase7aSupport::requiredPassword);
        registry.add("spring.jpa.database", () -> "POSTGRESQL");
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OrderNumberGenerator orderNumberGenerator;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private SellerRepository sellerRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CodCollectionService codCollectionService;

    @AfterAll
    static void resetDatabaseAfterTest() {
        LocalPostgresPhase7aSupport.resetDedicatedTestSchema();
    }

    @Test
    void startupPreservesFlywayPartialPaymentConstraintsAndCodCollectionWorks() {
        assertThat(flyway.info().applied()).hasSize(10);
        assertThat(flyway.info().pending()).isEmpty();
        assertThat(jdbcTemplate.queryForObject("SELECT current_database()", String.class))
                .isEqualTo(LocalPostgresPhase7aSupport.TEST_DATABASE);
        assertThat(jdbcTemplate.queryForObject("SELECT host(inet_server_addr())", String.class))
                .isEqualTo("127.0.0.1");

        assertThat(jdbcTemplate.queryForObject(
                "SELECT to_regclass('public.idx_users_email_lower') IS NOT NULL",
                Boolean.class
        )).isTrue();
        assertConstraintAllowsPartialPayment("orders", "orders_payment_status_check");
        assertConstraintAllowsPartialPayment("payments", "payments_status_check");

        String orderNumber = orderNumberGenerator.nextOrderNumber();
        String nextOrderNumber = orderNumberGenerator.nextOrderNumber();
        assertThat(nextOrderNumber).isNotEqualTo(orderNumber);

        String suffix = UUID.randomUUID().toString().replace("-", "");
        User admin = new User();
        admin.setFullName("Phase 7A COD Admin");
        admin.setEmail("phase7a-cod-admin-" + suffix + "@example.test");
        admin.setPasswordHash("test-password-hash");
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        admin = userRepository.saveAndFlush(admin);

        Seller seller = new Seller();
        seller.setShopName("Phase 7A COD Seller");
        seller.setSlug("phase7a-cod-" + suffix);
        seller.setCity("Coimbatore");
        seller.setState("Tamil Nadu");
        seller = sellerRepository.saveAndFlush(seller);

        Seller secondSeller = new Seller();
        secondSeller.setShopName("Phase 7A COD Seller Two");
        secondSeller.setSlug("phase7a-cod-two-" + suffix);
        secondSeller.setCity("Coimbatore");
        secondSeller.setState("Tamil Nadu");
        secondSeller = sellerRepository.saveAndFlush(secondSeller);

        Order order = new Order();
        order.setOrderNumber(orderNumber);
        order.setCustomerName("Phase 7A COD Customer");
        order.setCustomerEmail("phase7a-cod-customer-" + suffix + "@example.test");
        order.setCustomerPhone("+919999999999");
        order.setShippingAddress(shippingAddress());
        order.setTotalUnits(2);
        order.setSubtotalAmount(new BigDecimal("30.00"));
        order.setTotalAmount(new BigDecimal("30.00"));
        order.setStatus(OrderStatus.PLACED);
        order.setPaymentMethod(PaymentMethod.COD);
        order.setPaymentStatus(PaymentStatus.UNPAID);

        SellerOrder firstShipment = shipment(seller, orderNumber + "-S1", "10.00");
        SellerOrder secondShipment = shipment(secondSeller, orderNumber + "-S2", "20.00");
        order.addSellerOrder(firstShipment);
        order.addSellerOrder(secondShipment);
        orderRepository.saveAndFlush(order);

        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setProvider("CASH_ON_DELIVERY");
        payment.setPaymentMethod(PaymentMethod.COD);
        payment.setAmountInr(new BigDecimal("30.00"));
        payment.setAmountPaise(3000L);
        payment.setCurrency("INR");
        payment.setStatus(PaymentStatus.UNPAID);
        paymentRepository.saveAndFlush(payment);

        codCollectionService.recordCollection(
                orderNumber,
                firstShipment.getSubOrderNumber(),
                new BigDecimal("10.00"),
                admin
        );

        assertThat(orderRepository.findById(order.getId()).orElseThrow().getPaymentStatus())
                .isEqualTo(PaymentStatus.PARTIALLY_PAID);
        assertThat(paymentRepository.findTopByOrderIdOrderByCreatedAtDesc(order.getId()).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.PARTIALLY_PAID);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cod_collections WHERE seller_order_id = ?",
                Integer.class,
                firstShipment.getId()
        )).isEqualTo(1);
    }

    private void assertConstraintAllowsPartialPayment(String table, String constraint) {
        String definition = jdbcTemplate.queryForObject(
                "SELECT pg_get_constraintdef(oid) FROM pg_constraint "
                        + "WHERE conrelid = ?::regclass AND conname = ?",
                String.class,
                "public." + table,
                constraint
        );
        assertThat(definition).contains("PARTIALLY_PAID");
    }

    private static SellerOrder shipment(Seller seller, String number, String amount) {
        SellerOrder shipment = new SellerOrder();
        shipment.setSeller(seller);
        shipment.setSubOrderNumber(number);
        shipment.setSellerNameSnapshot("Phase 7A COD Seller");
        shipment.setSellerSlugSnapshot(seller.getSlug());
        shipment.setStatus(OrderStatus.SHIPPED);
        shipment.setTotalUnits(1);
        shipment.setSubtotalAmount(new BigDecimal(amount));
        shipment.setCommissionRate(new BigDecimal("0.00"));
        shipment.setCommissionAmount(new BigDecimal("0.00"));
        shipment.setNetSellerAmount(new BigDecimal(amount));
        return shipment;
    }

    private static ShippingAddress shippingAddress() {
        ShippingAddress address = new ShippingAddress();
        address.setAddressLine1("1 Test Street");
        address.setCity("Coimbatore");
        address.setState("Tamil Nadu");
        address.setPostalCode("641001");
        address.setCountry("India");
        return address;
    }
}
