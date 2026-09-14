# PayFlow - Phase 1 Complete

PayFlow is a microservices-based payment processing system. 

## Phase 1: Core Payment Engine

Phase 1 provides the foundational payment engine, capable of:
1. Creating payments
2. Processing payments safely via state transitions
3. Issuing partial or full refunds with stringent validation
4. Searching and paginating payment history
5. Standardizing error responses

### How to Run

1. **Start the database** (Ensure PostgreSQL is running on port 5432 or update `application.yml`).
2. **Run the Application**:
   ```bash
   cd payment-service
   ./mvnw spring-boot:run
   ```
3. **Access Swagger UI**:
   Navigate to [http://localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html) to interact with the API.

### Running Tests
The project uses Testcontainers for integration testing. To run tests:
```bash
# Note: Requires a running Docker daemon
cd payment-service
./mvnw clean verify
```

### Documentation
See the `payment-service/docs/` folder for architectural and design details.
