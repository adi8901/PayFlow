# PayFlow — Distributed Payment Processing Platform

PayFlow is a full-stack, event-driven microservices payment platform built with **Spring Boot**, **Apache Kafka**, **PostgreSQL**, **Redis**, **Resilience4j**, **React + TypeScript**, **Docker Compose**, **GitHub Actions**, and **Prometheus + Grafana**.

> **Important Disclaimer:** PayFlow uses **simulated** payment and refund processors for learning, portfolio, and interview demonstration purposes. **No real money is transferred.**

---

## Architecture Overview

```mermaid
flowchart LR
    UI["React + TypeScript UI\n(Nginx :3000)"] -->|/api/v1/**| GW["API Gateway\nSpring Cloud Gateway :8080\n(JWT + Correlation ID)"]
    GW -->|/api/v1/auth/**\n/api/v1/users/**| US["User Service :8082\n(BCrypt, JWT, RBAC)"]
    GW -->|/api/v1/payments/**| PS["Payment Service :8081\n(Idempotency, Cache, Rate Limit,\nResilience4j, @Version, Audit)"]

    US --> DB_U[("PostgreSQL\npayflow_user")]
    PS --> DB_P[("PostgreSQL\npayflow_payment")]
    PS --> REDIS[("Redis :6379\nCache + Lua Rate Limiter")]

    PS -->|payment.created| KAFKA["Apache Kafka :9092\n(+ .DLT topics)"]
    KAFKA -->|payment.created| FS["Fraud Service :8083"]
    FS -->|fraud.checked| KAFKA
    KAFKA -->|fraud.checked| PS
    PS -->|payment.completed| KAFKA
    KAFKA -->|payment.completed| NS["Notification Service :8084"]

    PROM["Prometheus :9090"] -->|scrape /actuator/prometheus| GW
    PROM --> US
    PROM --> PS
    PROM --> FS
    PROM --> NS
    GRAF["Grafana :3001"] --> PROM
```

### Payment Event Flow

```mermaid
sequenceDiagram
    actor User
    participant UI as React Frontend
    participant GW as API Gateway
    participant PS as Payment Service
    participant DB as PostgreSQL
    participant R as Redis
    participant K as Kafka
    participant FS as Fraud Service
    participant NS as Notification Service

    User->>UI: Create Payment (Idempotency-Key)
    UI->>GW: POST /api/v1/payments (Bearer JWT)
    GW->>PS: Forward + X-Correlation-ID
    PS->>R: Atomic Lua rate limit check
    PS->>DB: Reserve Idempotency-Key + Save Payment (INITIATED) + Audit Log
    PS->>K: Publish payment.created
    PS-->>UI: 201 Created (or X-Idempotency-Replayed: true)

    K->>FS: Consume payment.created
    FS->>FS: Evaluate risk (> 10,000 => REJECTED)
    FS->>K: Publish fraud.checked
    K->>PS: Consume fraud.checked
    PS->>DB: Update Status (APPROVED/REJECTED) + Audit Log
    PS->>R: Evict cached payment
    PS->>K: Publish payment.completed
    K->>NS: Consume payment.completed
    NS->>NS: Log simulated email notification
```

---

## Services & Ports

| Service | Port | Tech / Boot Version | Responsibility |
| --- | :---: | --- | --- |
| `frontend` | `3000` (dev `5173`) | React 18, TypeScript, Vite, Nginx | Auth UI, dashboard, filters, create/process/refund UI, audit timeline |
| `api-gateway` | `8080` | Spring Boot `3.3.4`, Cloud Gateway | Single entry point, CORS, JWT validation, `X-Correlation-ID` propagation |
| `payment-service` | `8081` | Spring Boot `4.1.1`, Java 17 | Core payment lifecycle, refunds, idempotency (`V4`), Redis caching & rate limiting, Resilience4j circuit breaker, `@Version` locking & audit logs (`V5`), Kafka topics & DLT |
| `user-service` | `8082` | Spring Boot `4.1.1`, Java 17 | Registration, login, BCrypt hashing, JWT issuance with role claims, `UserResponse` DTO |
| `fraud-service` | `8083` | Spring Boot `3.3.4`, Java 17 | Evaluates `payment.created` risk rules, emits `fraud.checked`, retries + `payment.created.DLT` |
| `notification-service` | `8084` | Spring Boot `3.3.4`, Java 17 | Consumes `payment.completed`, logs simulated notifications, retries + `payment.completed.DLT` |
| `prometheus` | `9090` | Prometheus `v2.55.1` | Scrapes `/actuator/prometheus` across all 5 backend services |
| `grafana` | `3001` | Grafana `11.3.1` | Provisioned `PayFlow Microservices Overview` dashboard |

---

## Core API Endpoints (via API Gateway `:8080`)

| Method | Path | Auth | Description |
| --- | --- | :---: | --- |
| `POST` | `/api/v1/auth/register` | Public | Register a new `ROLE_CUSTOMER` or `ROLE_MERCHANT` user |
| `POST` | `/api/v1/auth/login` | Public | Authenticate and receive a JWT `accessToken` |
| `GET` | `/api/v1/users/me` | JWT | Fetch current user profile (`UserResponse` — never exposes password) |
| `GET` | `/api/v1/payments` | JWT | Paginated search with `customerId`, `merchantId`, `status`, `currency`, date range |
| `POST` | `/api/v1/payments` | JWT | Create payment (`INITIATED`); optional `Idempotency-Key` header prevents duplicates |
| `GET` | `/api/v1/payments/{id}` | JWT | Get payment details (cached in Redis with 10m TTL) |
| `POST` | `/api/v1/payments/{id}/process` | JWT | Process `INITIATED` payment via Resilience4j circuit breaker & timeout |
| `POST` | `/api/v1/payments/{id}/refunds` | JWT | Issue full or partial refund for a `SUCCESS` payment |
| `GET` | `/api/v1/payments/{id}/refunds` | JWT | List refunds for a payment |
| `GET` | `/api/v1/payments/{id}/audit` | JWT | Chronological payment audit history |

---

## Quick Start

### Option A: Full Stack with Docker Compose
```bash
cp .env.example .env
docker compose up -d --build
```
- **Frontend:** http://localhost:3000
- **API Gateway:** http://localhost:8080
- **Swagger UI (Payment Service):** http://localhost:8081/swagger-ui.html
- **Prometheus:** http://localhost:9090
- **Grafana:** http://localhost:3001 (`admin` / `admin` by default)

### Option B: Local Development
```bash
# 1. Start infrastructure
docker compose up -d postgres zookeeper kafka redis

# 2. Run backend services (separate terminals)
cd payment-service && ./mvnw spring-boot:run
cd user-service && ./mvnw spring-boot:run
cd api-gateway && ./mvnw spring-boot:run
cd fraud-service && ./mvnw spring-boot:run
cd notification-service && ./mvnw spring-boot:run

# 3. Run React frontend (proxies /api to localhost:8080)
cd frontend && npm install && npm run dev
```

---

## Automated Tests & CI
GitHub Actions ([.github/workflows/ci.yml](.github/workflows/ci.yml)) runs Maven tests & packaging for all 5 Java services, `npm run build` for the React TypeScript frontend, and Docker build checks for all 6 images.

```bash
# Run unit & failure tests locally
cd payment-service && ./mvnw test -Dtest="!PaymentServiceApplicationTests,!PaymentIntegrationTest"
cd user-service && ./mvnw test
cd fraud-service && ./mvnw test
cd notification-service && ./mvnw test
cd api-gateway && ./mvnw test

# Build frontend
cd frontend && npm run build
```

---

## Phase-by-Phase Deliverables
- **Phase 1 (Days 1–7):** Core payment engine, PostgreSQL, Flyway `V1`–`V3`, refunds, search/pagination/sorting, validation, OpenAPI/Swagger, JUnit & Mockito tests.
- **Phase 2 (Days 8–15):** `user-service` (BCrypt + JWT + role claims), `api-gateway` routing & JWT validation, Kafka topics (`payment.created`, `fraud.checked`, `payment.completed`), `fraud-service`, `notification-service`.
- **Phase 3 (Days 16–22):** Redis caching + TTL + eviction, idempotency keys (`V4`), atomic Lua rate limiting (`429`), Kafka exponential-backoff retries & `.DLT` topics, Resilience4j circuit breaker + timeout (`503`), optimistic locking (`@Version`, `409`) & audit logs (`V5`), comprehensive failure tests.
- **Phase 4 (Days 23–30):** React + TypeScript dashboard (`frontend/`), Dockerfiles & full-stack Compose, GitHub Actions CI, Prometheus/Grafana monitoring, `X-Correlation-ID` structured logging, AWS EC2 deployment guide, resume bullets, and interview prep.

## Additional Documentation
- [AWS EC2 Deployment Guide](docs/DEPLOYMENT_AWS_EC2.md)
- [Resume Bullets, Demo Script & Interview Prep](docs/RESUME_AND_INTERVIEW_PREP.md)
