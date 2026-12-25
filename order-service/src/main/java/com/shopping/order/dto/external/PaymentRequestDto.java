package com.shopping.order.dto.external;

import java.math.BigDecimal;

public record PaymentRequestDto(
        Long orderId,
        Long userId,
        BigDecimal amount,
        String paymentMethod,
        String idempotencyKey,
        Boolean simulateFailure
) {
}
