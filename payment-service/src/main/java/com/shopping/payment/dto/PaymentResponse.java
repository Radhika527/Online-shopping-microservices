package com.shopping.payment.dto;

import com.shopping.payment.entity.PaymentMethod;
import com.shopping.payment.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentResponse(
        Long id,
        Long orderId,
        Long userId,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        PaymentStatus paymentStatus,
        String transactionReference,
        String idempotencyKey,
        String failureReason,
        LocalDateTime paymentDate,
        LocalDateTime updatedAt
) {
}
