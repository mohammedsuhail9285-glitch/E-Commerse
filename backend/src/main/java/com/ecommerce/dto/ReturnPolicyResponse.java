package com.ecommerce.dto;
import com.ecommerce.entity.ReturnPolicyScope;
import java.time.Instant;
public record ReturnPolicyResponse(Long id,ReturnPolicyScope scope,String category,Long productId,boolean eligible,boolean changeOfMindAllowed,String conditionRequirements,Instant updatedAt) {}
