package com.ecommerce.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResolvePaymentReviewRequest(@NotBlank @Size(max = 500) String note) {}
