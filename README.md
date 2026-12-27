# PayFlow Platform

PayFlow is a microservices-based payment processing system. 

## Phase 3: Reliability & Production Features (Completed)

Phase 3 hardens PayFlow against duplicate requests, traffic spikes, transient failures, downstream outages, and concurrent payment updates.

| Day | Feature | Implementation |
| --- | --- | --- |
| 16 | Redis Caching | `redis:7-alpine` in `docker-compose.yml`, transaction-aware `RedisCacheManager` (10m TTL, Jackson 3 serializer), `@Cacheable` on `getPayment`, eviction on `processPayment` & `FraudEventConsumer` |
| 17 | Idempotency Keys | Flyway `V4__create_idempotency_keys_table.sql`, optional `Idempotency-Key` header on `POST /api/v1/payments`, SHA-256 payload fingerprint, atomic `TransactionTemplate` + `saveAndFlush`, replay header `X-Idempotency-Replayed: true`, `409` on reuse mismatch / in-progress |
| 18 | Redis Rate Limiting | Atomic Lua fixed-window limiter (`RedisRateLimiterService`), `RateLimitInterceptor` on `/api/v1/payments/**`, separate write (10/min) and read (60/min) limits, `X-RateLimit-*` / `Retry-After` headers, HTTP `429` |
| 19 | Kafka Retry & DLT | `DefaultErrorHandler` + `ExponentialBackOffWithMaxRetries` (3 attempts, 1s × 2 backoff) + `DeadLetterPublishingRecoverer` across `payment-service` (`fraud.checked.DLT`), `fraud-service` (`payment.created.DLT`), and `notification-service` (`payment.completed.DLT`); `IllegalArgumentException` routed straight to DLT |
| 20 | Circuit Breaker & Timeout | Resilience4j `2.1.0` core `CircuitBreaker` + `TimeLimiter` wrapping `PaymentProcessor` (`ResilientPaymentProcessor`), fail-fast fallback mapped to HTTP `503 PAYMENT_GATEWAY_UNAVAILABLE` |
| 21 | Optimistic Locking & Audit Logs | Flyway `V5__add_version_and_audit_logs.sql`, `@Version` on `Payment` (`409 CONCURRENT_MODIFICATION`), `PaymentAuditService` logging lifecycle/fraud/refund transitions, `GET /api/v1/payments/{paymentId}/audit` |
| 22 | Testing & Docs | Unit, failure, serialization, concurrency-race, circuit-breaker, rate-limiter, DLT-routing, and audit tests in `payment-service` + compile verification across Kafka services |

### Key Phase 3 Configuration (`payment-service/src/main/resources/application.yml`)
- `spring.data.redis.*` & `spring.cache.redis.time-to-live: 10m`
- `payflow.rate-limit.{enabled,fail-open,write-max-requests,read-max-requests,window-seconds}`
- `payflow.kafka.retry.{initial-interval-ms,multiplier,max-interval-ms,max-attempts}`
- `payflow.resilience.{circuit-breaker.*,timeout-seconds}`

### Database Migrations (`payment-service`)
- `V1`–`V3`: Payments, indexes, refunds (Phase 1)
- `V4__create_idempotency_keys_table.sql`: Idempotency store (Day 17)
- `V5__add_version_and_audit_logs.sql`: `payments.version` + `payment_audit_logs` (Day 21)

### Phase 3 Verification Commands
```bash
# Start full infrastructure (PostgreSQL, Zookeeper, Kafka, Redis)
docker compose up -d

# Run payment-service unit & reliability test suite
cd payment-service && ./mvnw test -Dtest="!PaymentServiceApplicationTests,!PaymentIntegrationTest"

# Check Redis cache
docker exec -it payflow-redis redis-cli ping
docker exec -it payflow-redis redis-cli KEYS "payments::*"

# Test idempotency (repeat with same key -> same paymentId + X-Idempotency-Replayed: true)
curl -i -X POST http://localhost:8081/api/v1/payments \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: order-1001" \
  -d '{"customerId":101,"merchantId":5001,"amount":5000.00,"currency":"INR","paymentMethod":"CARD"}'

# Inspect payment audit trail
curl http://localhost:8081/api/v1/payments/{paymentId}/audit
```

## Phase 2: Microservices & Event-Driven Architecture (Completed)

This phase transforms PayFlow into a distributed platform with independent services and asynchronous event-driven communication using Kafka.

### Service Boundaries and Responsibilities

1. **Payment Service (Port 8081)**
   - Manages the core payment lifecycle (creation, processing, refunds).
   - Responsible for maintaining the state of payments.
   - Publishes `payment.created` and `payment.completed` events.
   - Consumes `fraud.checked` event to update payment status.
   - Database: `payflow_payment` (PostgreSQL)

2. **User Service (Port 8082)**
   - Manages user registration, login, and authentication.
   - Handles role-based access control (Customer vs. Merchant).
   - Responsible for issuing and verifying JWTs.
   - Database: `payflow_user` (PostgreSQL)

3. **API Gateway (Port 8080)**
   - Single entry point for all client requests.
   - Routes requests to `user-service` and `payment-service`.
   - Validates JWT tokens using a global filter for secure routes.

4. **Fraud Service (Port 8083)**
   - Consumes `payment.created` event.
   - Evaluates risk based on payment amount.
   - Publishes `fraud.checked` event with a decision (APPROVED/REJECTED).

5. **Notification Service (Port 8084)**
   - Consumes `payment.completed` event.
   - Logs simulated email notifications based on final payment outcome.

### Core Technologies
- Spring Boot 3 & Spring Cloud Gateway
- Spring Security & JJWT for Auth
- Apache Kafka & Zookeeper (via Docker Compose)
- PostgreSQL (via Docker Compose)

### How to Run

1. **Start the Infrastructure**:
   Ensure Docker is running, then run:
   ```bash
   docker-compose up -d
   ```
   *This provisions `payflow_payment` DB, `payflow_user` DB, Kafka, and Zookeeper.*

2. **Run the Services**:
   The project is a multi-module Maven project. Run each service independently or use your IDE to run all Spring Boot applications together:

   ```bash
   cd payment-service && ./mvnw spring-boot:run
   cd user-service && ./mvnw spring-boot:run
   cd api-gateway && ./mvnw spring-boot:run
   cd fraud-service && ./mvnw spring-boot:run
   cd notification-service && ./mvnw spring-boot:run
   ```

## Phase 1: Core Payment Engine

Phase 1 provides the foundational payment engine, capable of:
1. Creating payments
2. Processing payments safely via state transitions
3. Issuing partial or full refunds with stringent validation
4. Searching and paginating payment history
5. Standardizing error responses
