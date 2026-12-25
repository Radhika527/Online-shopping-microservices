# Technical Interview Guide — Online Shopping Microservices

A concise, practical guide for presenting this project in academic vivas or backend engineering interviews.

---

## 1. Two-Minute Project Pitch

> "I built a backend **Online Shopping Microservices** system using **Java 21, Spring Boot 3.5, Spring Cloud 2025.0, MySQL 8, RabbitMQ, Resilience4j, and Docker Compose**. Instead of a monolith or CRUD-only services, I split the domain into four independently deployable services—**Product, User, Order, and Payment**—each owning its own isolated MySQL schema with least-privilege database users. All external requests enter through a reactive **Spring Cloud API Gateway** backed by **Netflix Eureka** discovery and load balancing. Synchronous calls use **OpenFeign** wrapped with **Resilience4j** circuit breakers, retries, timeouts, and fallbacks. Asynchronous payment results flow back from Payment to Order over **RabbitMQ** with a Dead Letter Queue and idempotent consumption to prevent circular HTTP loops. On the business-logic side, I implemented backend-authoritative pricing, atomic stock deduction with compensation on failure, BCrypt password hashing, strict order status state transitions, and idempotency keys to stop duplicate orders and double charges."

---

## 2. Key Architecture Questions & Strong Answers

### Q1. Why use Database-per-Service instead of one shared MySQL database?
- **Loose coupling & independent deployment:** Services can change their schema without breaking other services.
- **Enforced boundaries:** Separate least-privilege DB users (`product_user`, `user_user`, etc.) prevent accidental cross-service SQL joins.
- **Trade-off:** You lose cross-service foreign keys and ACID joins, so we enforce referential integrity via REST/OpenFeign checks and eventual consistency via RabbitMQ + compensation logic.

### Q2. How do you prevent negative stock or overselling under concurrent orders?
- `ProductRepository.deductStockAtomically` executes a single conditional SQL update:
  `UPDATE products SET quantity = quantity - :qty, version = version + 1 WHERE id = :id AND quantity >= :qty`.
- The database row lock ensures two concurrent orders can never both deduct the last item. If `updatedRows == 0`, the service distinguishes missing product (`404`) from insufficient stock (`409 Conflict`).
- If a multi-item order succeeds on item 1 and fails on item 2, `OrderServiceImpl` compensates by calling `restoreStock` for item 1.

### Q3. Why don't you accept product prices from the client when placing an order?
- Client payloads are untrusted—a tampered request could send `price: 0.01`. `OrderItemRequest` omits `price` entirely. `OrderServiceImpl` fetches authoritative unit prices from Product Service, consolidates duplicate `productId` lines, and computes `subtotal`/`totalAmount` using `BigDecimal` (`scale=2, HALF_UP`).

### Q4. How do you prevent duplicate orders and double payments on network retries?
- Both `OrderController` and `PaymentController` accept an `Idempotency-Key` header (or body field), backed by unique DB constraints (`uk_orders_idempotency_key`, `uk_payments_idempotency_key`). Retrying with the same key returns `200 OK` with the original record.
- Payment Service additionally blocks a second charge on any order that already has a `SUCCESS` payment (`409 Conflict`).

### Q5. Why did you commit the `PENDING` order before calling Payment Service?
- Holding `@Transactional` open across an HTTP call causes two classic bugs:
  1. Payment Service calling back `GET /api/orders/{id}` gets **`404`** because the row isn't committed yet.
  2. Database connections are held hostage during slow network I/O, risking HikariCP pool exhaustion.
- Using `TransactionTemplate`, `OrderServiceImpl` commits `PENDING` first, closes the DB transaction, calls Payment Service, and then updates to `CONFIRMED` or `PAYMENT_FAILED` (+ stock restore) in a second short transaction.

### Q6. How do you avoid circular loops between Order Service and Payment Service?
- Payment Service **never** calls back `PUT /api/orders/{id}/status` synchronously. Instead, it publishes a `PaymentResultEvent` (`payment.completed` / `payment.failed`) to RabbitMQ (`shopping.events.exchange`).
- Order Service consumes `order.payment.result.queue` **idempotently**—if the order was already updated synchronously (or the message is redelivered), it logs and skips. Poison messages route to `order.payment.result.dlq` via the dead-letter exchange.

### Q7. How is Resilience4j configured so normal `4xx` errors don't trip circuit breakers?
- We explicitly list `ResourceNotFoundException`, `InsufficientStockException`, and `IllegalArgumentException` under `ignore-exceptions` in both CircuitBreaker and Retry configs, and re-throw them inside fallback methods. Only real transient infrastructure faults (`5xx`, timeouts, connection failures) trigger retries and open the breaker.
- We also included `spring-boot-starter-aop` because Resilience4j annotations silently do nothing without Spring AOP proxies.

### Q8. What version compatibility issue did you handle in Spring Cloud `2025.0.x`?
- Spring Cloud `2025.0.x` (*Northfields*, paired with Spring Boot `3.5.x`) replaced the legacy gateway starter with `spring-cloud-starter-gateway-server-webflux` and moved YAML route binding to `spring.cloud.gateway.server.webflux.*`. Using the old prefix causes routes to silently fail to load.

### Q9. How is User Service secured and ready for JWT authentication?
- Passwords are hashed with `BCryptPasswordEncoder` (`spring-security-crypto`)—plaintext passwords are never stored or logged, and `UserResponse` omits `passwordHash` completely.
- The password encoder is isolated in `PasswordConfig`, so adding full Spring Security + JWT/OAuth2 later requires no schema or DTO redesign.

### Q10. Why `BigDecimal` / `DECIMAL(19,2)` instead of `double`?
- Binary floating-point (`double`/`float`) introduces rounding errors (`0.1 + 0.2 = 0.30000000000000004`). Monetary values always require exact decimal arithmetic (`BigDecimal` in Java, `DECIMAL(19,2)` in MySQL).

---

## 3. Production Improvements You Can Mention
If asked "what would you add next for production?":
1. **Transactional Outbox Pattern** for atomic DB commit + RabbitMQ event publishing (eliminating the rare gap if the broker is down right after payment save).
2. **JWT Authentication & Role-Based Authorization** validated at API Gateway (and service-to-service tokens).
3. **Distributed Tracing** with OpenTelemetry / Micrometer Tracing + Zipkin/Tempo (correlation IDs across Gateway → Order → Payment → RabbitMQ).
4. **Database Migrations** using Flyway or Liquibase instead of raw SQL init scripts.
5. **Saga Orchestration / Scheduled Reconciliation Job** to automatically retry stuck `PENDING` orders whose payment service call timed out.
