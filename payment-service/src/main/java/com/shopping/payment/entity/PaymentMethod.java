package com.shopping.payment.entity;

/**
 * Simulated payment methods. No real card numbers or credentials are ever collected.
 * Mirrors the CHECK constraint in paymentdb-schema.sql.
 */
public enum PaymentMethod {
    UPI,
    NET_BANKING,
    WALLET,
    COD,
    SIMULATED_CARD
}
