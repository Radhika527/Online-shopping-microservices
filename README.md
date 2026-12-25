# Online Shopping Microservices Application

A backend-focused, production-style **Online Shopping Microservices** system built with **Java 21 LTS**, **Spring Boot `3.5.15`**, **Spring Cloud `2025.0.3` (*Northfields*)**, **MySQL 8.4**, **RabbitMQ 4**, **Resilience4j**, and **Docker Compose**.

---

## 1. Architecture Overview

```mermaid
flowchart LR
    Client["Client / Postman"] --> GW["API Gateway (:8080)"]
    GW -.-> Eureka["Eureka Server (:8761)"]

    GW -->|"/api/products/**"| PS["Product Service (:8081)"]
    GW -->|"/api/users/**"| US["User Service (:8082)"]
    GW -->|"/api/orders/**"| OS["Order Service (:8083)"]
    GW -->|"/api/payments/**"| PAY["Payment Service (:8084)"]

    PS --- PDB[("productdb")]
    US --- UDB[("userdb")]
    OS --- ODB[("orderdb")]
    PAY --- PAYDB[("paymentdb")]

    OS -->|"OpenFeign + Resilience4j"| US
    OS -->|"OpenFeign + Resilience4j"| PS
    OS -->|"OpenFeign + Resilience4j"| PAY
    PAY -->|"OpenFeign (direct payment verify)"| OS
    PAY -->|"RabbitMQ: payment.completed / payment.failed"| MQ[("RabbitMQ 4")]
    MQ -->|"Idempotent Consumer + DLQ"| OS

    PS -.-> Eureka
    US -.-> Eureka
    OS -.-> Eureka
    PAY -.-> Eureka
```

### Microservices Summary
| Service | Port | Database | Core Responsibility |
| :--- | :---: | :--- | :--- |
| `discovery-server` | `8761` | None | Netflix Eureka service registry & discovery |
| `api-gateway` | `8080` | None | Spring Cloud WebFlux gateway, `lb://` routing, CORS, logging, JSON error handling |
| `product-service` | `8081` | `productdb` | Product catalogue, search/filter, stock availability, atomic stock deduct/restore |
| `user-service` | `8082` | `userdb` | Customer registration/profiles, duplicate email guard, BCrypt password hashing |
| `order-service` | `8083` | `orderdb` | Order lifecycle, backend totals, duplicate-item merge, idempotency, state machine, stock compensation |
| `payment-service` | `8084` | `paymentdb` | Simulated payment processing (no real cards), unique `TXN-` refs, idempotency, refunds, async events |

---

## 2. Project Structure

```text
online-shopping-microservices/
├── discovery-server/      # Eureka Discovery Server (:8761)
├── api-gateway/           # Spring Cloud API Gateway (:8080)
├── product-service/       # Product & Inventory Service (:8081)
├── user-service/          # Customer Profile Service (:8082)
├── order-service/         # Order Lifecycle Service (:8083)
├── payment-service/       # Simulated Payment Service (:8084)
├── database/              # MySQL init scripts, least-privilege users, 4 DDL schemas
├── postman/               # Postman v2.1 collection, environment & API test guide
├── docs/                  # Technical interview preparation guide
├── docker-compose.yml     # Full 8-container Docker orchestration
├── .env.example           # Environment variable template (never commit .env)
├── .gitattributes         # Enforces LF line endings for Docker shell/SQL/YAML files
└── .gitignore
```

---

## 3. Database-per-Service Design

Four completely isolated MySQL 8 databases—each service connects **only** to its own schema via a dedicated least-privilege MySQL user (`product_user`, `user_user`, `order_user`, `payment_user`). Zero cross-database foreign keys or shared entity classes.

| Database | Tables | Key Constraints |
| :--- | :--- | :--- |
| `productdb` | `products` | `DECIMAL(19,2)` price, `CHECK (price > 0)`, `CHECK (quantity >= 0)`, `version` optimistic lock |
| `userdb` | `users` | `UNIQUE (email)`, `password_hash` (BCrypt only; never returned in API JSON) |
| `orderdb` | `orders`, `order_items` | Intra-DB FK `order_items.order_id → orders.id`, `UNIQUE (idempotency_key)`, status `CHECK`, `version` |
| `paymentdb` | `payments` | `UNIQUE (transaction_reference)`, `UNIQUE (idempotency_key)`, method/status `CHECK`, `DECIMAL(19,2)` |

See [database/README.md](./database/README.md) for standalone MySQL setup and isolation verification queries.

---

## 4. Microservice Communication Flow

1. **All external traffic enters through `api-gateway` (`:8080`)**, which discovers targets via Eureka (`lb://service-name`).
2. **End-to-end checkout (`POST /api/orders`):**
   - Checks `idempotencyKey` (returns `200 OK` replay if already submitted).
   - Validates customer via OpenFeign → `user-service` (`Resilience4j` CB + retry).
   - Consolidates duplicate `productId` lines and checks availability + authoritative prices via OpenFeign → `product-service`.
   - Atomically deducts stock for all items (compensates earlier deductions if a later item fails).
   - Commits `PENDING` order via `TransactionTemplate` **before** calling `payment-service` (prevents uncommitted-row `404`s).
   - Calls `payment-service` via OpenFeign when `paymentMethod` is supplied:
     - `SUCCESS` → transitions order `PENDING → CONFIRMED`.
     - `FAILED` → transitions order `PENDING → PAYMENT_FAILED` and restores deducted stock.
     - Service unavailable → keeps order safely in `PENDING` for retry.
3. **Asynchronous payment notifications (RabbitMQ):**
   - `payment-service` publishes `payment.completed` / `payment.failed` to `shopping.events.exchange`.
   - `order-service` consumes from durable queue `order.payment.result.queue` (with DLQ `order.payment.result.dlq` on `shopping.events.dlx`) **idempotently**, updating order status safely even when payments are submitted directly via `POST /api/payments`.
4. **Resilience4j:**
   - Protects all Feign adapters (`userService`, `productService`, `paymentService`, `orderService`) with circuit breakers, retries, `5s` timeouts, and fallbacks.
   - Ignores `4xx` business errors (`ResourceNotFoundException`, `InsufficientStockException`, `IllegalArgumentException`) so normal client errors never trip breakers.

---

## 5. Security (JWT Authentication & Gateway Hardening)

- **`POST /api/auth/login` (`user-service`):** Validates BCrypt password hash and issues an HS256-signed JWT (`sub=userId`, `email`, `name`, `iss=online-shopping`, `exp=JWT_EXPIRATION_SECONDS`).
- **API Gateway (`JwtAuthenticationFilter`):**
  - **Public routes:** `OPTIONS /**`, `POST /api/auth/login`, `POST /api/users` (registration), `GET /api/products/**`, `/actuator/health|info|gateway/routes`.
  - **Protected routes (require `Authorization: Bearer <token>`):** `GET/PUT/DELETE /api/users/**`, `POST/PUT/DELETE /api/products/**`, all `/api/orders/**`, all `/api/payments/**`.
  - **Internal-only block:** External calls to `/api/products/{id}/stock/deduct` and `/stock/restore` return **`403 Forbidden`**.
  - **Header anti-spoofing:** Strips client-supplied `X-Authenticated-*` headers and propagates verified claims downstream.
- **HTTP security headers (`SecurityHeadersFilter`):** `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `Cache-Control: no-store`.
- **Production override (`docker-compose.prod.yml`):** Hides MySQL, RabbitMQ, Eureka, and internal service ports from the host; exposes **only** API Gateway (`8080`), enforces non-default RabbitMQ credentials, and sets memory limits.
  ```bash
  docker compose -f docker-compose.yml -f docker-compose.prod.yml --env-file .env up --build -d
  ```
- **Least-privilege secrets:** Only `user-service` and `api-gateway` receive `JWT_SECRET` (never hardcoded; `.env` is gitignored).

---

## 6. REST API Reference (Via API Gateway `:8080`)

| Service | Method | Path | Success | Notes |
| :--- | :--- | :--- | :---: | :--- |
| **Products** | `POST` | `/api/products` | `201` | Create product (`Location` header) |
| | `GET` | `/api/products?category=&search=` | `200` | List / filter products |
| | `GET` | `/api/products/{id}` | `200` | Get product by ID |
| | `PUT` | `/api/products/{id}` | `200` | Update product |
| | `DELETE` | `/api/products/{id}` | `204` | Delete product |
| | `GET` | `/api/products/{id}/availability?quantity={q}` | `200` | Stock check + authoritative price |
| | `POST` | `/api/products/{id}/stock/deduct` | `200` | Atomic deduction (`409` insufficient) |
| | `POST` | `/api/products/{id}/stock/restore` | `200` | Atomic restore (compensation) |
| **Users** | `POST` | `/api/users` | `201` | Register user (BCrypt, `409` dup email) |
| | `GET` | `/api/users` | `200` | List users (no password hashes) |
| | `GET` | `/api/users/{id}` | `200` | Get user by ID |
| | `PUT` | `/api/users/{id}` | `200` | Update profile (optional password) |
| | `DELETE` | `/api/users/{id}` | `204` | Delete user |
| **Orders** | `POST` | `/api/orders` | `201` / `200` | Place order (supports `Idempotency-Key`) |
| | `GET` | `/api/orders?userId=&status=` | `200` | List orders (newest first) |
| | `GET` | `/api/orders/{id}` | `200` | Get order by ID |
| | `PUT` | `/api/orders/{id}/status` | `200` | Transition status (`409` invalid; restores stock on cancel) |
| **Payments** | `POST` | `/api/payments` | `201` / `200` | Simulated payment (`simulateFailure` flag) |
| | `GET` | `/api/payments/{id}` | `200` | Get payment by ID |
| | `GET` | `/api/payments?orderId=&userId=` | `200` | Payment history |
| | `POST` | `/api/payments/{id}/refund` | `200` | Refund `SUCCESS` payment |

Full sample JSON request/response bodies are in [postman/API-TEST-GUIDE.md](./postman/API-TEST-GUIDE.md).

---

## 7. Running the Application

### Option A: Docker Compose (Recommended — No Local Java/Maven Needed)
```powershell
cd online-shopping-microservices
Copy-Item .env.example .env
# Edit .env and replace all change_me_* passwords with your own values

docker compose --env-file .env up --build -d
docker compose ps
```
Dashboards:
- **ShopSphere Storefront UI:** http://localhost:3000
- **API Gateway:** http://localhost:8080
- **Eureka Dashboard:** http://localhost:8761
- **RabbitMQ Management:** http://localhost:15672

Stop everything:
```powershell
docker compose down        # add -v to reset DB and RabbitMQ volumes
```

### Option B: Local Development (Requires JDK 21 LTS & Maven)
1. Start MySQL 8 (and RabbitMQ for Stage 10 events) — e.g.:
   ```powershell
   docker compose --env-file .env -f database/docker-compose.mysql.yml up -d
   ```
2. Set per-service DB environment variables from `.env`.
3. Start services in order: `discovery-server` → `product-service`, `user-service`, `order-service`, `payment-service` → `api-gateway` (`mvn spring-boot:run` in each folder).

---

## 8. Testing

### Unit, WebMvc & Repository Tests (107 Written Test Cases)
Run inside each service directory (uses H2 in MySQL mode, Eureka & RabbitMQ disabled in test profile):
```powershell
mvn test
```

### End-to-End Postman Testing
1. Import [postman/online-shopping-microservices.postman_collection.json](./postman/online-shopping-microservices.postman_collection.json) and [postman/local.postman_environment.json](./postman/local.postman_environment.json).
2. Run folders `01` → `05` in order (covers all 18 scenarios + resilience/idempotency checks).
3. Wait ~1 second between Payment (`13`) and Order Status Update (`15a`) so the async RabbitMQ event confirms Order #1.

---

## 9. Additional Documentation
- [database/README.md](./database/README.md) — MySQL setup & least-privilege isolation tests
- [postman/API-TEST-GUIDE.md](./postman/API-TEST-GUIDE.md) — Sample payloads, failure testing, and SQL verification queries
- [docs/INTERVIEW-GUIDE.md](./docs/INTERVIEW-GUIDE.md) — Technical interview walkthrough & architecture Q&A
