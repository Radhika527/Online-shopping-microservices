package com.shopping.order.messaging;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Event payload published by Payment Service after processing a simulated payment.
 */
public record PaymentResultEvent(
        String eventId,
        Long orderId,
        Long paymentId,
        Long userId,
        BigDecimal amount,
        String paymentStatus,
        String transactionReference,
        String failureReason,
        LocalDateTime occurredAt
) {
}
