package com.shopping.order.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Intentionally omits price so clients cannot tamper with monetary totals.
 * Unit prices are always fetched authoritatively from Product Service.
 */
public record OrderItemRequest(
        @NotNull(message = "Product ID is required")
        Long productId,

        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Item quantity must be at least 1")
        Integer quantity
) {
}
