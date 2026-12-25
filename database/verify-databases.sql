-- =============================================================================
-- Stage 2: Database & Schema Verification Queries
-- Run as root to confirm all four databases, tables, constraints, and users.
-- =============================================================================

SHOW DATABASES WHERE `Database` IN ('productdb', 'userdb', 'orderdb', 'paymentdb');

SELECT TABLE_SCHEMA, TABLE_NAME, ENGINE, TABLE_COLLATION
FROM INFORMATION_SCHEMA.TABLES
WHERE TABLE_SCHEMA IN ('productdb', 'userdb', 'orderdb', 'paymentdb')
ORDER BY TABLE_SCHEMA, TABLE_NAME;

SELECT TABLE_SCHEMA, TABLE_NAME, CONSTRAINT_NAME, CONSTRAINT_TYPE
FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS
WHERE TABLE_SCHEMA IN ('productdb', 'userdb', 'orderdb', 'paymentdb')
ORDER BY TABLE_SCHEMA, TABLE_NAME, CONSTRAINT_TYPE, CONSTRAINT_NAME;

SELECT User, Host
FROM mysql.user
WHERE User IN ('product_user', 'user_user', 'order_user', 'payment_user')
ORDER BY User;
