package com.shopping.payment.entity;

/**
 * Payment lifecycle states. Mirrors the CHECK constraint in paymentdb-schema.sql.
 */
public enum PaymentStatus {
    PENDING,
    SUCCESS,
    FAILED,
    REFUNDED
}
