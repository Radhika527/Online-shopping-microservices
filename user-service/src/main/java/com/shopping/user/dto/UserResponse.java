package com.shopping.user.dto;

import java.time.LocalDateTime;

/**
 * Public user representation. Password hashes are intentionally excluded.
 */
public record UserResponse(
        Long id,
        String fullName,
        String email,
        String phoneNumber,
        String address,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
