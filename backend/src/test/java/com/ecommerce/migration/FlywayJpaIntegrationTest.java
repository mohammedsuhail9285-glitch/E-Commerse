package com.ecommerce.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ecommerce.dto.CreateOrderRequest;
import com.ecommerce.dto.OrderItemRequest;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.dto.SellerOrderPayloads.SellerOrderDetailResponse;
import com.ecommerce.dto.SellerProductDashboardStatsResponse;
import com.ecommerce.dto.SellerProductResponse;
import com.ecommerce.dto.ShippingAddressRequest;
import com.ecommerce.dto.UpdateOrderStatusRequest;
import com.ecommerce.entity.BusinessType;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductApprovalStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerApprovalStatus;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.ProductReviewRepository;
import com.ecommerce.repository.OrderItemRepository;
import com.ecommerce.repository.NotificationRepository;
import com.ecommerce.repository.CodCollectionRepository;
import com.ecommerce.repository.SellerKycDocumentRepository;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.service.AdminOrderService;
import com.ecommerce.service.CodCollectionService;
import com.ecommerce.service.AdminProductModerationService;
import com.ecommerce.service.OrderService;
import com.ecommerce.service.ProductService;
import com.ecommerce.service.SellerOrderService;
import com.ecommerce.service.SellerProductService;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verifies full Spring Boot startup with Flyway V1 through V10 execution, Hibernate schema validation
 * ({@code ddl-auto=validate}), {@code ProductSeeder}, and {@code ProductService} on an isolated
 * in-memory database.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:shopsphere_flyway_jpa;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.database=H2",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true",
        "spring.flyway.baseline-on-migrate=false",
        "app.seed.enabled=true",
        "app.orders.sequence-init=false",
        "app.security.admin-init=false",
        "app.payments.expiration-job-enabled=false"
})
@org.springframework.test.context.ContextConfiguration(classes = com.ecommerce.EcommerceApplication.class)
@ActiveProfiles("dev")
class FlywayJpaIntegrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SellerRepository sellerRepository;

    @Autowired
    private SellerKycDocumentRepository sellerKycDocumentRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductService productService;

    @Autowired
    private SellerProductService sellerProductService;

    @Autowired
    private AdminProductModerationService adminProductModerationService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private SellerOrderService sellerOrderService;

    @Autowired
    private AdminOrderService adminOrderService;

    @Autowired
    private CodCollectionService codCollectionService;

    @Autowired
    private CodCollectionRepository codCollectionRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProductReviewRepository productReviewRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Test
    @Transactional
    void phaseSixQueriesValidateAndNotificationInsertionIsIdempotent() {
        User customer = new User();
        customer.setFullName("Phase Six Test Customer");
        customer.setEmail("phase6-" + UUID.randomUUID() + "@shopsphere.test");
        customer.setPasswordHash("test-password-hash");
        customer.setRole(Role.CUSTOMER);
        customer.setActive(true);
        customer = userRepository.saveAndFlush(customer);

        assertThat(orderItemRepository.findReviewEligiblePurchases(customer.getId(), OrderStatus.DELIVERED))
                .isEmpty();
        assertThat(productReviewRepository.findRatingSummariesByProductIds(
                productRepository.findByActiveTrue().stream().map(Product::getId).toList()))
                .isEmpty();

        String eventKey = "phase6-test:" + UUID.randomUUID();
        assertThat(notificationRepository.insertIfAbsent(
                customer.getId(), eventKey, "ORDER", "Test", "Test notification", "/notifications"))
                .isEqualTo(1);
        assertThat(notificationRepository.insertIfAbsent(
                customer.getId(), eventKey, "ORDER", "Test", "Test notification", "/notifications"))
                .isZero();
        assertThat(notificationRepository.countByRecipientIdAndReadAtIsNull(customer.getId())).isEqualTo(1);
    }

    @Test
    void freshDatabaseRunsV1ToV10ValidatesJpaSchemaAndEnforcesMultiSellerModerationAndSplittingEndToEnd() {
        assertThat(flyway.info().applied()).hasSize(10);
        assertThat(jdbcTemplate.queryForObject("select numeric_precision from information_schema.columns "
                + "where table_name = 'seller_earnings_ledger' and column_name = 'amount'", Integer.class)).isEqualTo(12);
        assertThat(jdbcTemplate.queryForObject("select numeric_scale from information_schema.columns "
                + "where table_name = 'seller_payouts' and column_name = 'requested_amount'", Integer.class)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("select count(*) from information_schema.table_constraints "
                + "where lower(table_name) = 'seller_earnings_ledger' and lower(constraint_name) = 'uk_seller_earnings_ledger_idempotency'",
                Integer.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("select count(*) from information_schema.table_constraints "
                + "where lower(table_name) = 'seller_payouts' and lower(constraint_name) = 'seller_payouts_lifecycle_check'",
                Integer.class)).isEqualTo(1);

        Seller defaultSeller = sellerRepository.resolveDefaultHouseSeller();
        assertThat(defaultSeller.getShopName()).isEqualTo("ShopSphere Direct");
        assertThat(defaultSeller.getSlug()).isEqualTo("shopsphere-direct");
        assertThat(defaultSeller.getApprovalStatus()).isEqualTo(SellerApprovalStatus.APPROVED);
        assertThat(defaultSeller.getHouseSeller()).isTrue();
        assertThat(defaultSeller.getActive()).isTrue();
        assertThat(defaultSeller.getOwnerName()).isEqualTo("ShopSphere Operations");
        assertThat(defaultSeller.getBusinessName()).isEqualTo("ShopSphere Direct");
        assertThat(defaultSeller.getBusinessType()).isEqualTo(BusinessType.PRIVATE_LIMITED);
        assertThat(defaultSeller.getServiceCities()).isEqualTo("Pollachi, Coimbatore");
        assertThat(defaultSeller.getCommissionRate()).isEqualByComparingTo("0.00");
        assertThat(sellerKycDocumentRepository.count()).isZero();

        List<Product> seededProducts = productRepository.findByActiveTrue();
        assertThat(seededProducts).hasSize(8);
        assertThat(seededProducts).allSatisfy(product ->
                assertThat(product.getSeller().getId()).isEqualTo(defaultSeller.getId())
        );

        ProductResponse created = productService.createProduct(new ProductRequest(
                "Coimbatore Filter Coffee Maker",
                "Stainless steel South Indian filter coffee brewer",
                new BigDecimal("1299.00"),
                "Home & Kitchen",
                "ShopSphere",
                "HMK-CBE-CF01",
                null,
                15,
                true
        ));
        assertThat(created.id()).isNotNull();
        assertThat(created.sellerName()).isEqualTo("ShopSphere Direct");

        Product persisted = productRepository.findWithSellerById(created.id()).orElseThrow();
        assertThat(persisted.getSeller().getId()).isEqualTo(defaultSeller.getId());
        assertThat(persisted.getApprovalStatus()).isEqualTo(ProductApprovalStatus.APPROVED);
        assertThat(persisted.isStorefrontVisible()).isTrue();

        // Multi-seller end-to-end check: create approved vendor + admin user
        User adminUser = new User();
        adminUser.setFullName("Moderation Admin");
        adminUser.setEmail("mod-admin@shopsphere.test");
        adminUser.setPasswordHash("hashed");
        adminUser.setRole(Role.ADMIN);
        adminUser.setActive(true);
        userRepository.saveAndFlush(adminUser);

        User vendorUser = new User();
        vendorUser.setFullName("Meera Sundaram");
        vendorUser.setEmail("meera-vendor@shopsphere.test");
        vendorUser.setPasswordHash("hashed");
        vendorUser.setRole(Role.SELLER);
        vendorUser.setActive(true);
        vendorUser = userRepository.saveAndFlush(vendorUser);

        Seller vendor = new Seller();
        vendor.setUser(vendorUser);
        vendor.setOwnerName("Meera Sundaram");
        vendor.setShopName("Pollachi Organics");
        vendor.setSlug("pollachi-organics");
        vendor.setBusinessName("Pollachi Organics Prop");
        vendor.setBusinessType(BusinessType.PROPRIETORSHIP);
        vendor.setCity("Pollachi");
        vendor.setState("Tamil Nadu");
        vendor.setServiceCities("Pollachi, Coimbatore");
        vendor.setApprovalStatus(SellerApprovalStatus.APPROVED);
        vendor.setActive(true);
        vendor.setHouseSeller(false);
        vendor = sellerRepository.saveAndFlush(vendor);

        SellerProductResponse sellerItem = sellerProductService.createSellerProduct(vendorUser.getId(), new ProductRequest(
                "Pollachi Wood Pressed Oil",
                "Pure sesame and coconut oil blend",
                new BigDecimal("650.00"),
                "Organic Grocery",
                "Pollachi Organics",
                "POL-ORG-01",
                "https://res.cloudinary.com/demo/image/upload/v1/oil.jpg",
                8,
                true
        ));
        assertThat(sellerItem.approvalStatus()).isEqualTo(ProductApprovalStatus.PENDING_REVIEW);

        // Pending product must NOT appear in storefront queries, batch, categories, or checkout
        Long itemId = sellerItem.id();
        assertThatThrownBy(() -> productService.getProductById(itemId, false))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(productService.getProductsByIds(List.of(itemId))).isEmpty();
        assertThat(productService.getCategories(false)).doesNotContain("Organic Grocery");
        assertThat(productService.getProducts("POL-ORG-01", null, null, null, null, false, "createdAt", "desc", 0, 12).content())
                .isEmpty();

        CreateOrderRequest checkoutReq = new CreateOrderRequest(
                null,
                "Customer",
                "cust@shopsphere.test",
                "9876543210",
                new ShippingAddressRequest("10 Main Rd", null, "Coimbatore", "Tamil Nadu", "641001", "India"),
                List.of(new OrderItemRequest(itemId, 1))
        );
        assertThatThrownBy(() -> orderService.placeOrder(checkoutReq))
                .isInstanceOf(BadRequestException.class);

        // Stats aggregate works cleanly
        SellerProductDashboardStatsResponse statsPending = sellerProductService.getSellerDashboardStats(vendorUser.getId());
        assertThat(statsPending.totalProducts()).isEqualTo(1L);
        assertThat(statsPending.pendingReviewProducts()).isEqualTo(1L);
        assertThat(statsPending.liveProducts()).isZero();

        // Admin approves -> visible on storefront and batch
        SellerProductResponse approvedItem = adminProductModerationService.approveProduct(itemId, adminUser.getEmail());
        assertThat(approvedItem.approvalStatus()).isEqualTo(ProductApprovalStatus.APPROVED);
        assertThat(productService.getProductById(itemId, false).sellerName()).isEqualTo("Pollachi Organics");
        assertThat(productService.getProducts("POL-ORG-01", null, null, null, null, false, "createdAt", "desc", 0, 12).content())
                .hasSize(1);
        assertThat(productService.getCategories(false)).contains("Organic Grocery");

        // Price edit keeps APPROVED & visible
        SellerProductResponse priceEdited = sellerProductService.updateSellerProduct(vendorUser.getId(), itemId, new ProductRequest(
                "Pollachi Wood Pressed Oil",
                "Pure sesame and coconut oil blend",
                new BigDecimal("690.00"),
                "Organic Grocery",
                "Pollachi Organics",
                "POL-ORG-01",
                "https://res.cloudinary.com/demo/image/upload/v1/oil.jpg",
                8,
                true
        ));
        assertThat(priceEdited.approvalStatus()).isEqualTo(ProductApprovalStatus.APPROVED);
        assertThat(productService.getProductById(itemId, false).price()).isEqualByComparingTo("690.00");

        // Content edit reverts to PENDING_REVIEW and hides immediately
        SellerProductResponse nameEdited = sellerProductService.updateSellerProduct(vendorUser.getId(), itemId, new ProductRequest(
                "Pollachi Ultra Pure Oil",
                "Pure sesame and coconut oil blend",
                new BigDecimal("690.00"),
                "Organic Grocery",
                "Pollachi Organics",
                "POL-ORG-01",
                "https://res.cloudinary.com/demo/image/upload/v1/oil.jpg",
                8,
                true
        ));
        assertThat(nameEdited.approvalStatus()).isEqualTo(ProductApprovalStatus.PENDING_REVIEW);
        assertThatThrownBy(() -> productService.getProductById(itemId, false))
                .isInstanceOf(ResourceNotFoundException.class);

        // Re-approve, then suspend seller -> public storefront & checkout immediately hide & reject
        adminProductModerationService.approveProduct(itemId, adminUser.getEmail());
        assertThat(productService.getProductById(itemId, false).id()).isEqualTo(itemId);

        vendor.setApprovalStatus(SellerApprovalStatus.SUSPENDED);
        vendor.setActive(false);
        sellerRepository.saveAndFlush(vendor);

        assertThatThrownBy(() -> productService.getProductById(itemId, false))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(productService.getProductsByIds(List.of(itemId))).isEmpty();
        assertThatThrownBy(() -> orderService.placeOrder(checkoutReq))
                .isInstanceOf(BadRequestException.class);

        // Phase 3 end-to-end: reactivate vendor + another seller, place split multi-seller checkout
        vendor.setApprovalStatus(SellerApprovalStatus.APPROVED);
        vendor.setActive(true);
        vendor.setCommissionRate(new BigDecimal("10.00"));
        sellerRepository.saveAndFlush(vendor);

        User otherVendorUser = new User();
        otherVendorUser.setFullName("Other Vendor");
        otherVendorUser.setEmail("othervendor@shopsphere.test");
        otherVendorUser.setPasswordHash("hashed");
        otherVendorUser.setRole(Role.SELLER);
        otherVendorUser.setActive(true);
        otherVendorUser = userRepository.saveAndFlush(otherVendorUser);

        Seller otherVendor = new Seller();
        otherVendor.setUser(otherVendorUser);
        otherVendor.setShopName("Kovai Spices");
        otherVendor.setSlug("kovai-spices");
        otherVendor.setApprovalStatus(SellerApprovalStatus.APPROVED);
        otherVendor.setActive(true);
        sellerRepository.saveAndFlush(otherVendor);

        OrderResponse splitOrder = orderService.placeOrder(new CreateOrderRequest(
                "idem-jpa-phase3-split",
                "Divya Buyer",
                "divya@shopsphere.test",
                "9876543210",
                new ShippingAddressRequest("10 Main Rd", null, "Coimbatore", "Tamil Nadu", "641001", "India"),
                List.of(
                        new OrderItemRequest(created.id(), 1),
                        new OrderItemRequest(itemId, 2)
                ),
                PaymentMethod.COD
        )).order();

        assertThat(splitOrder.sellerOrders()).hasSize(2);
        String houseSubNo = splitOrder.sellerOrders().get(0).subOrderNumber();
        String vendorSubNo = splitOrder.sellerOrders().get(1).subOrderNumber();
        assertThat(productRepository.findById(itemId).orElseThrow().getStockQuantity()).isEqualTo(6);

        // Cross-seller IDOR blocked
        Long otherUserId = otherVendorUser.getId();
        assertThatThrownBy(() -> sellerOrderService.getSellerOrderDetails(otherUserId, vendorSubNo))
                .isInstanceOf(ResourceNotFoundException.class);

        // Vendor cancels unpaid COD shipment -> restores ONLY itemId stock (6 -> 8); house product stock stays untouched
        SellerOrderDetailResponse cancelledVendorSub = sellerOrderService.updateSellerOrderStatus(
                vendorUser.getId(),
                vendorSubNo,
                new UpdateOrderStatusRequest(OrderStatus.CANCELLED, null, null, "Out of harvest")
        );
        assertThat(cancelledVendorSub.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(productRepository.findById(itemId).orElseThrow().getStockQuantity()).isEqualTo(8);
        // Initial stock for created.id() was 15 (line 129), minus 1 unit ordered above = 14 remaining.
        assertThat(productRepository.findById(created.id()).orElseThrow().getStockQuantity()).isEqualTo(14);

        // Admin fulfills ShopSphere Direct sub-order -> parent status derives cleanly from active shipment
        adminOrderService.updateSellerOrderStatus(
                splitOrder.orderNumber(),
                houseSubNo,
                new UpdateOrderStatusRequest(OrderStatus.CONFIRMED, null, null, null)
        );
        adminOrderService.updateSellerOrderStatus(
                splitOrder.orderNumber(),
                houseSubNo,
                new UpdateOrderStatusRequest(OrderStatus.SHIPPED, "BLUEDART-55", "BlueDart", null)
        );
        OrderResponse reloaded = orderService.lookupGuestOrder(splitOrder.orderNumber(), "divya@shopsphere.test");
        assertThat(reloaded.status()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(reloaded.fulfillmentSummary()).contains("2 seller shipments");

        adminOrderService.updateSellerOrderStatus(
                splitOrder.orderNumber(),
                houseSubNo,
                new UpdateOrderStatusRequest(OrderStatus.DELIVERED, null, null, null)
        );
        OrderResponse deliveredUnpaid = orderService.lookupGuestOrder(
                splitOrder.orderNumber(), "divya@shopsphere.test"
        );
        assertThat(deliveredUnpaid.paymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        assertThat(deliveredUnpaid.sellerOrders())
                .filteredOn(shipment -> shipment.subOrderNumber().equals(houseSubNo))
                .singleElement()
                .satisfies(shipment -> assertThat(shipment.paymentStatus()).isEqualTo(PaymentStatus.UNPAID));

        BigDecimal payableAmount = reloaded.sellerOrders().stream()
                .filter(shipment -> shipment.subOrderNumber().equals(houseSubNo))
                .findFirst()
                .orElseThrow()
                .subtotalAmount();
        codCollectionService.recordCollection(
                splitOrder.orderNumber(), houseSubNo, payableAmount, adminUser
        );
        OrderResponse paidAfterCollection = orderService.lookupGuestOrder(
                splitOrder.orderNumber(), "divya@shopsphere.test"
        );
        assertThat(paidAfterCollection.paymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(codCollectionRepository.count()).isEqualTo(1);
        assertThat(paidAfterCollection.sellerOrders())
                .filteredOn(shipment -> shipment.subOrderNumber().equals(houseSubNo))
                .singleElement()
                .satisfies(shipment -> {
                    assertThat(shipment.paymentStatus()).isEqualTo(PaymentStatus.PAID);
                    assertThat(shipment.codCollection().amount()).isEqualByComparingTo(payableAmount);
                });
    }
}
