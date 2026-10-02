# PayFlow Platform

PayFlow is a microservices-based payment processing system. 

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
