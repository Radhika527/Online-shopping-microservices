package com.shopping.payment.dto;

import com.shopping.payment.entity.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Simulated payment request. Real card numbers, CVV, and expiry dates are never accepted.
 */
public record PaymentCreateRequest(
        @NotNull(message = "Order ID is required")
        Long orderId,

        @NotNull(message = "User ID is required")
        Long userId,

        @NotNull(message = "Payment amount is required")
        @DecimalMin(value = "0.01", message = "Payment amount must be greater than zero")
        @Digits(integer = 17, fraction = 2, message = "Payment amount must have at most 17 integer digits and 2 decimal places")
        BigDecimal amount,

        @NotNull(message = "Payment method is required")
        PaymentMethod paymentMethod,

        @Size(max = 100, message = "Idempotency key cannot exceed 100 characters")
        String idempotencyKey,

        /** Educational test flag to deterministically simulate a declined payment. */
        Boolean simulateFailure
) {
}
