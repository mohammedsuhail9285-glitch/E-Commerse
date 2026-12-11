package com.ecommerce.dto;

import com.ecommerce.entity.ReturnPolicyScope;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReturnPolicyRequest(@NotNull ReturnPolicyScope scope, @Size(max=80) String category,
        Long productId, boolean eligible, boolean changeOfMindAllowed,
        @NotBlank @Size(max=1000) String conditionRequirements) {}
