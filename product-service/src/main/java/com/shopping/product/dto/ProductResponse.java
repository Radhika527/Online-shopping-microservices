package com.shopping.product.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ProductResponse(
        Long id,
        String name,
        String description,
        BigDecimal price,
        Integer quantity,
        String category,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
