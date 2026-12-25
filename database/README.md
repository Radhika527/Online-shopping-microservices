# Stage 2: MySQL Database Setup & Configuration

Four isolated MySQL 8 databases enforce the **database-per-service** pattern:

| Database | Owner Service | Port | Env Vars | Tables |
| :--- | :--- | :---: | :--- | :--- |
| `productdb` | `product-service` | 8081 | `PRODUCT_DB_NAME`, `PRODUCT_DB_USER`, `PRODUCT_DB_PASSWORD` | `products` |
| `userdb` | `user-service` | 8082 | `USER_DB_NAME`, `USER_DB_USER`, `USER_DB_PASSWORD` | `users` |
| `orderdb` | `order-service` | 8083 | `ORDER_DB_NAME`, `ORDER_DB_USER`, `ORDER_DB_PASSWORD` | `orders`, `order_items` |
| `paymentdb` | `payment-service` | 8084 | `PAYMENT_DB_NAME`, `PAYMENT_DB_USER`, `PAYMENT_DB_PASSWORD` | `payments` |

### Key Design Decisions
- **Strict isolation:** Each service has its own least-privilege MySQL user granted access **only** to its own database.
- **No cross-DB foreign keys:** `orders.user_id`, `order_items.product_id`, `payments.order_id`, and `payments.user_id` are logical references validated over REST (OpenFeign) in Stage 9.
- **Exact money representation:** All monetary columns use `DECIMAL(19, 2)` matching Java `BigDecimal`.
- **Integrity & concurrency:** MySQL 8 `CHECK` constraints, `UNIQUE` constraints (`email`, `transaction_reference`, `idempotency_key`), and `version` columns for JPA optimistic locking (`@Version`).
- **No secrets in Git:** Credentials are read strictly from environment variables (`.env` is gitignored).

---

## Option A: Start with Docker (Recommended)

From `online-shopping-microservices/`:

```powershell
# 1. Create your local .env from the template and replace placeholder passwords
Copy-Item .env.example .env

# 2. Start MySQL 8.4 (automatically runs init scripts + all 4 schemas)
docker compose --env-file .env -f database/docker-compose.mysql.yml up -d

# 3. Check container health
docker compose -f database/docker-compose.mysql.yml ps

# 4. Run verification queries
Get-Content database/verify-databases.sql | docker exec -i shopping-mysql sh -c 'mysql -u root -p"$MYSQL_ROOT_PASSWORD"'
```

### Verify Least-Privilege Isolation
```powershell
# Should SUCCEED (product_user reading productdb)
docker exec -i shopping-mysql sh -c 'mysql -u "$PRODUCT_DB_USER" -p"$PRODUCT_DB_PASSWORD" -e "SHOW TABLES IN productdb;"'

# Should FAIL with Access denied (product_user trying to read userdb)
docker exec -i shopping-mysql sh -c 'mysql -u "$PRODUCT_DB_USER" -p"$PRODUCT_DB_PASSWORD" -e "SHOW TABLES IN userdb;"'
```

To reset and re-run init scripts from scratch:
```powershell
docker compose -f database/docker-compose.mysql.yml down -v
```

---

## Option B: Local MySQL 8 Server

```powershell
# 1. Create databases
Get-Content database/init/01-create-databases.sql | mysql -u root -p

# 2. Copy database/init/02-create-users-local.sql.template to a local temp file,
#    replace CHANGE_ME_* passwords, and execute it (do not commit it).

# 3. Apply schemas
Get-Content database/schema/productdb-schema.sql | mysql -u root -p
Get-Content database/schema/userdb-schema.sql | mysql -u root -p
Get-Content database/schema/orderdb-schema.sql | mysql -u root -p
Get-Content database/schema/paymentdb-schema.sql | mysql -u root -p

# 4. Verify
Get-Content database/verify-databases.sql | mysql -u root -p
```
