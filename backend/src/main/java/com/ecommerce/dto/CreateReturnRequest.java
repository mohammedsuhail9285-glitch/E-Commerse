package com.ecommerce.dto;

import com.ecommerce.entity.ReturnReason;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateReturnRequest(@NotNull Long sellerOrderId, @NotNull ReturnReason reason,
        @NotBlank @Size(max = 1000) String description) {}
