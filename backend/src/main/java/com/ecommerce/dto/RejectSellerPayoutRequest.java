package com.ecommerce.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectSellerPayoutRequest(@NotBlank @Size(max = 500) String reason) {}
