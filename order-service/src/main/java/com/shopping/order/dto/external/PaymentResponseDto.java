package com.shopping.order.dto.external;

import java.math.BigDecimal;

public record PaymentResponseDto(
        Long id,
        Long orderId,
        Long userId,
        BigDecimal amount,
        String paymentMethod,
        String paymentStatus,
        String transactionReference,
        String failureReason
) {
}
