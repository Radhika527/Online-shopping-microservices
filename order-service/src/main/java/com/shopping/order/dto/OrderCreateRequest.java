package com.shopping.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record OrderCreateRequest(
        @NotNull(message = "User ID is required")
        Long userId,

        @NotEmpty(message = "Order must contain at least one item")
        @Valid
        List<OrderItemRequest> items,

        @Size(max = 100, message = "Idempotency key cannot exceed 100 characters")
        String idempotencyKey,

        @Pattern(
                regexp = "^(UPI|NET_BANKING|WALLET|COD|SIMULATED_CARD)$",
                message = "Payment method must be one of UPI, NET_BANKING, WALLET, COD, SIMULATED_CARD"
        )
        String paymentMethod,

        Boolean simulatePaymentFailure
) {
    public OrderCreateRequest(Long userId, List<OrderItemRequest> items, String idempotencyKey) {
        this(userId, items, idempotencyKey, null, null);
    }
}
