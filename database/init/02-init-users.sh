#!/bin/sh
set -eu

# =============================================================================
# Stage 2: Create Least-Privilege Per-Service MySQL Users (Docker Entrypoint)
# Reads credentials strictly from environment variables (no hardcoded secrets).
# Each service user is granted access ONLY to its own database.
# =============================================================================

: "${MYSQL_ROOT_PASSWORD:?MYSQL_ROOT_PASSWORD must be set}"

: "${PRODUCT_DB_NAME:=productdb}"
: "${PRODUCT_DB_USER:?PRODUCT_DB_USER must be set}"
: "${PRODUCT_DB_PASSWORD:?PRODUCT_DB_PASSWORD must be set}"

: "${USER_DB_NAME:=userdb}"
: "${USER_DB_USER:?USER_DB_USER must be set}"
: "${USER_DB_PASSWORD:?USER_DB_PASSWORD must be set}"

: "${ORDER_DB_NAME:=orderdb}"
: "${ORDER_DB_USER:?ORDER_DB_USER must be set}"
: "${ORDER_DB_PASSWORD:?ORDER_DB_PASSWORD must be set}"

: "${PAYMENT_DB_NAME:=paymentdb}"
: "${PAYMENT_DB_USER:?PAYMENT_DB_USER must be set}"
: "${PAYMENT_DB_PASSWORD:?PAYMENT_DB_PASSWORD must be set}"

mysql -u root -p"${MYSQL_ROOT_PASSWORD}" <<SQL
CREATE USER IF NOT EXISTS '${PRODUCT_DB_USER}'@'%' IDENTIFIED BY '${PRODUCT_DB_PASSWORD}';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES, DROP
    ON \`${PRODUCT_DB_NAME}\`.* TO '${PRODUCT_DB_USER}'@'%';

CREATE USER IF NOT EXISTS '${USER_DB_USER}'@'%' IDENTIFIED BY '${USER_DB_PASSWORD}';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES, DROP
    ON \`${USER_DB_NAME}\`.* TO '${USER_DB_USER}'@'%';

CREATE USER IF NOT EXISTS '${ORDER_DB_USER}'@'%' IDENTIFIED BY '${ORDER_DB_PASSWORD}';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES, DROP
    ON \`${ORDER_DB_NAME}\`.* TO '${ORDER_DB_USER}'@'%';

CREATE USER IF NOT EXISTS '${PAYMENT_DB_USER}'@'%' IDENTIFIED BY '${PAYMENT_DB_PASSWORD}';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES, DROP
    ON \`${PAYMENT_DB_NAME}\`.* TO '${PAYMENT_DB_USER}'@'%';

FLUSH PRIVILEGES;
SQL

echo "Initialized least-privilege MySQL users for productdb, userdb, orderdb, and paymentdb."
