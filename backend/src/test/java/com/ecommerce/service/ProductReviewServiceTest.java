package com.ecommerce.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.dto.CreateProductReviewRequest;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductReview;
import com.ecommerce.entity.ProductReviewStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.User;
import com.ecommerce.exception.DuplicateResourceException;
import com.ecommerce.exception.ForbiddenOperationException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.OrderItemRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.ProductReviewRepository;
import com.ecommerce.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ProductReviewServiceTest {
    @Mock ProductReviewRepository reviews;
    @Mock OrderItemRepository orderItems;
    @Mock ProductRepository products;
    @Mock SellerAccountService sellerAccounts;
    @Mock UserRepository users;
    @Mock NotificationService notifications;

    private ProductReviewService service;
    private User customer;
    private OrderItem purchase;

    @BeforeEach
    void setUp() {
        service = new ProductReviewService(reviews, orderItems, products, sellerAccounts, users, notifications);
        customer = new User();
        customer.setId(11L);
        customer.setFullName("Test Customer");
        customer.setRole(Role.CUSTOMER);
        customer.setActive(true);

        Product product = new Product();
        product.setId(21L);
        product.setName("Test Product");
        Seller seller = new Seller();
        seller.setId(31L);
        purchase = new OrderItem();
        purchase.setId(41L);
        purchase.setProduct(product);
        purchase.setSeller(seller);
        purchase.setProductName("Test Product");
    }

    @Test
    void reviewRequiresActiveCustomerAndDeliveredPurchaseOwnership() {
        when(users.findById(11L)).thenReturn(Optional.of(customer));
        when(orderItems.findDeliveredPurchase(41L, 11L, OrderStatus.DELIVERED)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.create(
                11L, new CreateProductReviewRequest(41L, 5, "Great", "Works well")));
        verify(reviews, never()).saveAndFlush(any(ProductReview.class));
        verify(notifications, never()).reviewSubmitted(any(ProductReview.class));
    }

    @Test
    void deliveredPurchaseCreatesPendingVerifiedReviewAndDuplicatePurchaseIsRejected() {
        when(users.findById(11L)).thenReturn(Optional.of(customer));
        when(orderItems.findDeliveredPurchase(41L, 11L, OrderStatus.DELIVERED)).thenReturn(Optional.of(purchase));
        when(reviews.existsByOrderItemId(41L)).thenReturn(false);
        when(reviews.saveAndFlush(any(ProductReview.class))).thenAnswer(invocation -> {
            ProductReview saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 51L);
            return saved;
        });

        var response = service.create(11L, new CreateProductReviewRequest(41L, 5, " Great ", " Works well "));

        assertEquals(51L, response.id());
        assertEquals(21L, response.productId());
        assertEquals("Great", response.title());
        assertEquals(ProductReviewStatus.PENDING, response.status());
        assertEquals(true, response.verifiedPurchase());
        verify(notifications).reviewSubmitted(any(ProductReview.class));

        when(reviews.existsByOrderItemId(41L)).thenReturn(true);
        assertThrows(DuplicateResourceException.class, () -> service.create(
                11L, new CreateProductReviewRequest(41L, 5, "Again", "Again")));
    }

    @Test
    void sellerOrInactiveAccountCannotSubmitCustomerReview() {
        customer.setRole(Role.SELLER);
        when(users.findById(11L)).thenReturn(Optional.of(customer));
        assertThrows(ForbiddenOperationException.class, () -> service.create(
                11L, new CreateProductReviewRequest(41L, 5, "Great", "Works well")));
    }
}
