package com.ecommerce.dto;

import com.ecommerce.entity.Role;
import java.time.Instant;

/**
 * Safe public representation of an authenticated user (excludes password hash and secrets).
 */
public record UserResponse(
        Long id,
        String fullName,
        String email,
        String phone,
        Role role,
        Boolean active,
        Instant createdAt
) {
}
