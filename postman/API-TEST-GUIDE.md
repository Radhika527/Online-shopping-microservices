# Stage 11: API Testing & Database Verification Guide

Import [online-shopping-microservices.postman_collection.json](./online-shopping-microservices.postman_collection.json) and [local.postman_environment.json](./local.postman_environment.json) into Postman. All client requests enter through **API Gateway (`http://localhost:8080`)**.

---

## Automated Maven Test Suites (Run Per Service)

| Service | Test Classes | Written Test Cases |
| :--- | :--- | :---: |
| `product-service` | `ProductServiceImplTest` (16), `ProductControllerTest` (10), `ProductRepositoryTest` (4) | **30** |
| `user-service` | `UserServiceImplTest` (10), `UserControllerTest` (7), `UserRepositoryTest` (2) | **19** |
| `order-service` | `OrderStatusTest` (2), `OrderServiceImplTest` (12), `OrderControllerTest` (7), `OrderRepositoryTest` (2), `PaymentResultEventListenerTest` (3) | **26** |
| `payment-service` | `PaymentServiceImplTest` (12), `PaymentControllerTest` (7), `PaymentRepositoryTest` (2) | **21** |
| `discovery-server` | `DiscoveryServerApplicationTests` (1) | **1** |
| `api-gateway` | `ApiGatewayApplicationTests` (1) | **1** |
| **Total** | | **98** |

---

## Sample Request & Response Bodies (Every Endpoint)

### 1. User Service (`/api/users`)
**`POST /api/users`** → `201 Created`
```json
// Request
{
  "fullName": "Asha Rao",
  "email": "asha.rao@example.com",
  "password": "StrongPassword123",
  "phoneNumber": "+91 9876543210",
  "address": "42 MG Road, Bengaluru"
}

// Response (password hash NEVER returned)
{
  "id": 1,
  "fullName": "Asha Rao",
  "email": "asha.rao@example.com",
  "phoneNumber": "+91 9876543210",
  "address": "42 MG Road, Bengaluru",
  "createdAt": "2026-12-25T15:00:00",
  "updatedAt": "2026-12-25T15:00:00"
}
```

### 2. Product Service (`/api/products`)
**`POST /api/products`** → `201 Created`
```json
// Request
{
  "name": "Mechanical Keyboard",
  "description": "RGB backlit wireless keyboard",
  "price": 89.99,
  "quantity": 10,
  "category": "Electronics"
}

// Response
{
  "id": 1,
  "name": "Mechanical Keyboard",
  "description": "RGB backlit wireless keyboard",
  "price": 89.99,
  "quantity": 10,
  "category": "Electronics",
  "createdAt": "2026-12-25T15:00:00",
  "updatedAt": "2026-12-25T15:00:00"
}
```

**`GET /api/products/1/availability?quantity=2`** → `200 OK`
```json
{
  "productId": 1,
  "productName": "Mechanical Keyboard",
  "unitPrice": 89.99,
  "availableQuantity": 10,
  "requestedQuantity": 2,
  "inStock": true
}
```

**`POST /api/products/1/stock/deduct`** → `200 OK` (or `409 Conflict` if insufficient)
```json
{ "quantity": 2 }
```

### 3. Order Service (`/api/orders`)
**`POST /api/orders`** (Header: `Idempotency-Key: order-demo-001`) → `201 Created` (or `200 OK` on replay)
```json
// Request (prices are intentionally NOT accepted from clients)
{
  "userId": 1,
  "items": [
    { "productId": 1, "quantity": 2 }
  ],
  "paymentMethod": "UPI",
  "simulatePaymentFailure": false
}

// Response
{
  "id": 1,
  "userId": 1,
  "totalAmount": 179.98,
  "orderStatus": "CONFIRMED",
  "idempotencyKey": "order-demo-001",
  "orderDate": "2026-12-25T15:05:00",
  "updatedAt": "2026-12-25T15:05:01",
  "orderItems": [
    {
      "id": 1,
      "productId": 1,
      "productName": "Mechanical Keyboard",
      "quantity": 2,
      "price": 89.99,
      "subtotal": 179.98
    }
  ]
}
```

**`PUT /api/orders/1/status`** → `200 OK` (or `409 Conflict` on invalid transition)
```json
{ "status": "PROCESSING" }
```

### 4. Payment Service (`/api/payments`)
**`POST /api/payments`** (Header: `Idempotency-Key: pay-demo-001`) → `201 Created`
```json
// Request
{
  "orderId": 1,
  "userId": 1,
  "amount": 179.98,
  "paymentMethod": "UPI",
  "simulateFailure": false
}

// Response
{
  "id": 1,
  "orderId": 1,
  "userId": 1,
  "amount": 179.98,
  "paymentMethod": "UPI",
  "paymentStatus": "SUCCESS",
  "transactionReference": "TXN-20261225-A1B2C3D4E5F6",
  "idempotencyKey": "pay-demo-001",
  "failureReason": null,
  "paymentDate": "2026-12-25T15:05:01",
  "updatedAt": "2026-12-25T15:05:01"
}
```

---

## Service Failure Test (Scenario 18)
1. Stop `product-service` (port `8081`).
2. Send `POST http://localhost:8080/api/orders` with valid `userId` and `items`.
3. Expected: `503 Service Unavailable` JSON from `order-service` after Resilience4j retries + fallback (`GET /actuator/circuitbreakers` increments failure metrics and opens the `productService` breaker after threshold is met).
4. Restart `product-service` — after `15s`, the breaker enters `HALF_OPEN`, verifies recovery, and returns to `CLOSED`.

---

## Database Verification Queries (Post-Run)
```sql
-- Verify stock decreased by 2 (and restored for failed payment order)
SELECT id, name, price, quantity, version FROM productdb.products;

-- Verify password is stored strictly as BCrypt hash ($2a$...)
SELECT id, full_name, email, LEFT(password_hash, 7) AS hash_prefix FROM userdb.users;

-- Verify order totals & statuses
SELECT id, user_id, total_amount, order_status, idempotency_key FROM orderdb.orders;
SELECT id, order_id, product_id, quantity, price, subtotal FROM orderdb.order_items;

-- Verify payment records & unique transaction references
SELECT id, order_id, amount, payment_method, payment_status, transaction_reference FROM paymentdb.payments;
```
