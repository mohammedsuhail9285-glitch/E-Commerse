package com.ecommerce.mapper;

import com.ecommerce.dto.UserResponse;
import com.ecommerce.entity.User;

/**
 * Maps between {@link User} entities and safe API user responses (never exposing password hashes).
 */
public final class UserMapper {

    private UserMapper() {
    }

    public static UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole(),
                user.getActive(),
                user.getCreatedAt()
        );
    }
}
