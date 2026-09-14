# PayFlow Architecture

PayFlow Phase 1 is a Core Payment Engine designed to process payments and handle refunds reliably.

## Tech Stack
* **Java 17** & **Spring Boot 3**
* **PostgreSQL** (Database)
* **Flyway** (Database Migrations)
* **Spring Data JPA** & **Hibernate**
* **JUnit 5**, **Mockito**, **Testcontainers** (Testing)
* **Springdoc OpenAPI** (Swagger UI)

## Core Components
1. **Controllers (Presentation Layer)**
   - `PaymentController`: Exposes REST endpoints for payment creation, processing, refunds, and history.
   - Handled via `GlobalExceptionHandler` to translate exceptions into standard JSON error responses.

2. **Services (Business Logic)**
   - `PaymentService`: Core payment lifecycle and state machine logic (INITIATED -> PROCESSING -> SUCCESS/FAILED). Includes search/pagination logic using `Specification`.
   - `RefundService`: Manages partial/full refunds and enforces business rules (cannot refund beyond paid amount, can only refund SUCCESS payments).
   - *Processors*: Simulated components (`SimulatedPaymentProcessorImpl`, `SimulatedRefundProcessorImpl`) acting as placeholders for real banking gateways.

3. **Repositories (Data Access)**
   - `PaymentRepository`
   - `RefundRepository`

4. **Database Design**
   - `payments` table: Tracks transactions.
   - `refunds` table: Tracks refunds tied to a `payment_id`.
   - Optimized with B-Tree indexes on `payment_reference`, `refund_reference`, and `status`.

## Architectural Rules
1. **Transactional Integrity**: All state transitions (`@Transactional`) guarantee database atomicity.
2. **Immutability of Core Fields**: Payment amounts and original currencies are never altered.
3. **Optimized Searches**: Dynamic searching relies on `JpaSpecificationExecutor` allowing any combination of filters to hit the database directly rather than in-memory.
