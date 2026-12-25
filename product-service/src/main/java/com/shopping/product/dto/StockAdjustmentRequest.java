package com.shopping.product.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record StockAdjustmentRequest(
        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Adjustment quantity must be at least 1")
        Integer quantity
) {
}
