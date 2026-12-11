package com.ecommerce.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class ProductReviewTest {

    @Test
    void editingAnApprovedReviewReturnsItToPendingAndInvalidatesPreviousModeration() {
        ProductReview review = new ProductReview(
                new Product(), new Seller(), new User(), new OrderItem(), 5, "Great", "Works well");
        User admin = new User();
        review.moderate(admin, ProductReviewStatus.APPROVED, null, Instant.now());

        review.edit(4, "Updated", "Still works well");

        assertEquals(ProductReviewStatus.PENDING, review.getStatus());
        assertEquals(3, review.getRevision());
        assertEquals(4, review.getRating());
        assertEquals(null, review.getModeratedAt());
        assertEquals(null, review.getModeratedBy());
    }

    @Test
    void rejectionRequiresAReasonAndRemovedReviewsCannotBeChangedByCustomer() {
        ProductReview review = new ProductReview(
                new Product(), new Seller(), new User(), new OrderItem(), 2, "Poor", "Did not work");
        assertThrows(IllegalArgumentException.class,
                () -> review.moderate(new User(), ProductReviewStatus.REJECTED, " ", Instant.now()));

        review.deleteByCustomer();
        assertThrows(IllegalStateException.class, () -> review.edit(3, "Changed", "Changed text"));
    }
}
