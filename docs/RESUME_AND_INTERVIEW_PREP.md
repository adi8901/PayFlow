# PayFlow — Resume Bullets, Demo Script & Interview Prep

## 1. ATS-Friendly Resume Project Description

**PayFlow — Distributed Payment Processing Platform** | *Java 17, Spring Boot, Spring Cloud Gateway, Apache Kafka, PostgreSQL, Redis, Resilience4j, React, TypeScript, Docker, Prometheus, Grafana, GitHub Actions*
- Architected a 5-service event-driven payment platform (**Payment**, **User**, **Fraud**, **Notification**, **API Gateway**) with JWT authentication (BCrypt, HMAC-SHA256, role claims) and a React + TypeScript operations dashboard.
- Engineered reliability patterns for payment integrity: PostgreSQL-backed **idempotency keys** with SHA-256 request fingerprinting to prevent duplicate charges under concurrent retries, **optimistic locking (`@Version`)** with `409 Conflict` handling, and an immutable **payment audit log** timeline.
- Improved read latency and traffic safety using **Redis** transaction-aware caching (TTL + invalidation on payment/fraud status transitions) and an atomic **Lua fixed-window rate limiter** returning HTTP `429` with `X-RateLimit-*` and `Retry-After` headers.
- Implemented fault-tolerant async processing via **Apache Kafka** with exponential-backoff retries, non-retryable exception classification, and **Dead Letter Topics (`.DLT`)** across consumer services, plus **Resilience4j** circuit breaker and timeout fallbacks (`503`).
- Containerized all 6 application components with multi-stage Dockerfiles, full-stack **Docker Compose**, **GitHub Actions CI**, **Prometheus/Grafana** dashboards, and `X-Correlation-ID` MDC log tracing; verified with **52 automated unit/failure tests** and a production TypeScript build.

---

## 2. Two-Minute Demo Walkthrough Script
1. **Architecture intro (15s):** Show the Mermaid diagram in `README.md` — 5 Spring Boot microservices, React + TypeScript UI, PostgreSQL, Redis, Kafka, Prometheus/Grafana. Mention simulated payments.
2. **Auth & Gateway (20s):** Register a user on `/register` (BCrypt hashed), sign in on `/login`, show JWT attached by Axios and validated at `api-gateway`.
3. **Create payment + Idempotency (25s):** Create a payment on `/payments/new` (e.g., ₹5,000), then resubmit with the **exact same `Idempotency-Key`** — highlight the blue replay banner (`X-Idempotency-Replayed: true`) proving no duplicate row was created.
4. **Sync + Async flows (25s):** Show payment details (`INITIATED`), click **Process Payment** (or demonstrate > ₹10,000 flagged `REJECTED` by Fraud Service over Kafka), issue a partial refund, and inspect the **Audit History** timeline.
5. **Reliability & Observability (25s):** Show `redis-cli KEYS "payments::*"` / HTTP `429` rate limit, Kafka `.DLT` routing, and the **PayFlow Microservices Overview** Grafana dashboard (request rate, p95 latency, errors, heap) plus `[corr=...]` logs.
6. **CI/CD & Tests (10s):** Point to `.github/workflows/ci.yml` and the 52 passing tests across all 5 services.

---

## 3. Top PayFlow Interview Questions & Talking Points

1. **How does your idempotency implementation handle two simultaneous duplicate requests?**
   - Both pass through `IdempotencyService`, which uses `TransactionTemplate` + `saveAndFlush()` to insert the `idempotency_key` PK as `IN_PROGRESS` **before** calling `createPayment()`. PostgreSQL's primary key lock lets one request win and throws `DataIntegrityViolationException` on the loser — which catches it outside the aborted transaction, re-reads the winner's committed record, validates the SHA-256 `request_hash`, and replays the original `PaymentResponse` without duplicating the payment or Kafka event.
2. **Why store idempotency keys in PostgreSQL instead of only in Redis?**
   - Redis is great for caching and rate limiting, but idempotency is a financial correctness guarantee. Storing keys in the same PostgreSQL transaction as `payments` guarantees atomicity (if payment creation rolls back, the key reservation rolls back too) and durability across Redis restarts.
3. **Why did you make `RedisCacheManager` transaction-aware?**
   - Without `.transactionAware()`, cache puts/evictions happen before the database transaction commits. If the DB transaction rolls back, Redis can hold phantom data or prematurely evict a valid record.
4. **Why use a Lua script for Redis rate limiting instead of separate `INCR` and `EXPIRE` calls?**
   - If the application crashes between `INCR` and `EXPIRE`, the key lives forever and permanently blocks that client. Running both inside a single Redis Lua script guarantees atomic execution.
5. **How do you handle a poison-pill Kafka message vs. a transient failure?**
   - `DefaultErrorHandler` uses `ExponentialBackOffWithMaxRetries` (3 attempts, 1s → 2s → 4s capped at 10s) for transient errors, and `addNotRetryableExceptions(IllegalArgumentException.class)` sends malformed UUID messages **immediately** to `<topic>.DLT` via `DeadLetterPublishingRecoverer`, preserving original topic/error headers without blocking the partition.
6. **How did you avoid Spring Boot 4 vs Spring Boot 3 conflicts with Resilience4j?**
   - `payment-service` uses Spring Boot `4.1.1`, while `resilience4j-spring-boot3` targets Boot 3 AOP/autoconfigure. I integrated core `resilience4j-circuitbreaker` and `resilience4j-timelimiter` `2.1.0` programmatically via `ResilienceConfig` and a `@Primary ResilientPaymentProcessor` wrapper, keeping zero Spring version conflicts and straightforward unit testing.
7. **Explain optimistic locking (`@Version`) vs. pessimistic locking (`SELECT FOR UPDATE`).**
   - Optimistic locking assumes low contention and avoids holding DB row locks across requests; Hibernate checks `WHERE id = ? AND version = ?` on update and throws `ObjectOptimisticLockingFailureException` (mapped to HTTP `409 CONCURRENT_MODIFICATION`). Pessimistic locking would block threads during high read/write overlap.
8. **How do you prevent leaking sensitive fields like password hashes from `user-service`?**
   - Both defense-in-depth layers: `@JsonIgnore` on `User.password` and mapping to a dedicated `UserResponse` DTO in `GET /api/v1/users/me`.
9. **How do you trace a request across microservices?**
   - `CorrelationIdFilter` in `api-gateway`, `payment-service`, and `user-service` reads or generates `X-Correlation-ID`, forwards it in headers, echoes it in the response, and stores it in SLF4J `MDC` so every log line includes `[corr=<uuid>]`.
10. **What would you add next for true production scale?**
    - Transactional Outbox pattern (so DB commit + Kafka publish are strictly atomic), distributed tracing (OpenTelemetry + Tempo/Jaeger), Kubernetes/Helm manifests, automated DB backups, real PSP webhook verification, and centralized secrets management (AWS Secrets Manager / Vault).
