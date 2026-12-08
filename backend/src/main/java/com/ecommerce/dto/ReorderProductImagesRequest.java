package com.ecommerce.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Request payload specifying the ordered list of gallery image IDs for a product.
 */
public record ReorderProductImagesRequest(
        @NotEmpty(message = "Image order list is required")
        List<@NotNull(message = "Image ID must not be null") Long> imageIds
) {
}
