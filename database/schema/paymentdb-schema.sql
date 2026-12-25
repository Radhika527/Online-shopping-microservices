-- =============================================================================
-- Schema: paymentdb (Owned exclusively by Payment Service - port 8084)
-- Educational payment simulation only. NEVER store real card details.
-- Note: order_id and user_id are logical references only (no cross-DB FKs).
-- =============================================================================

USE paymentdb;

CREATE TABLE IF NOT EXISTS payments (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    payment_method VARCHAR(30) NOT NULL,
    payment_status VARCHAR(20) NOT NULL,
    transaction_reference VARCHAR(64) NOT NULL,
    idempotency_key VARCHAR(100) NULL,
    failure_reason VARCHAR(255) NULL,
    payment_date DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_payments_transaction_ref UNIQUE (transaction_reference),
    CONSTRAINT uk_payments_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT chk_payments_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_payments_method_valid CHECK (
        payment_method IN ('UPI', 'NET_BANKING', 'WALLET', 'COD', 'SIMULATED_CARD')
    ),
    CONSTRAINT chk_payments_status_valid CHECK (
        payment_status IN ('PENDING', 'SUCCESS', 'FAILED', 'REFUNDED')
    ),
    INDEX idx_payments_order_id (order_id),
    INDEX idx_payments_user_id (user_id),
    INDEX idx_payments_status (payment_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
