# practice-bank
This is a bank application as a practice exercise.

**The exercise:**

Context
A small bank wants a microservice that manages customer accounts and moves money between them. It will
later be called by other internal services, so the API must be predictable, validated, and return clear errors.
Money must never be created or lost.
Technical constraints
• Java 17 or newer, Spring Boot 3.x, Maven or Gradle.
• Storage: an in-memory H2 database (with JPA) or plain in-memory storage. No external database needed.
• No authentication or user interface required.
• The application must start with a single command (e.g. ./mvnw spring-boot:run).
Domain
Entity Fields
Account id, ownerName, currency (ISO 4217 code, e.g. EUR, HUF), balance, createdAt
Transfer id, sourceAccountId, targetAccountId, amount, currency, createdAt
Must-have requirements
1. Create an account
POST /api/accounts
{ "ownerName": "Anna Kovacs", "currency": "EUR", "initialBalance": 1000.00 }
• Returns 201 Created with the created account.
• ownerName is required; currency must be a valid 3-letter code; initialBalance must be zero or positive.
2. Get an account
GET /api/accounts/{id}
• Returns 200 OK with the account, or 404 Not Found if it does not exist.
3. Make a transfer
POST /api/transfers
{ "sourceAccountId": 1, "targetAccountId": 2, "amount": 250.50 }
• Returns 201 Created with the created transfer.
• The amount must be positive and have at most 2 decimal places.
• Both accounts must exist; the source and target must be different accounts.CommentHighlight
• Both accounts must have the same currency (no currency conversion).
• The source account must have a sufficient balance.
• Both balances change together, or neither changes.
4. List an account's transfers
GET /api/accounts/{id}/transfers
• Returns every transfer where the account is the source or the target, newest first.
• Returns 404 if the account does not exist.
5. Error handling
Every error returns a consistent JSON body and a suitable HTTP status code (choose and justify them in the
README), for example:
{ "timestamp": "2026-11-30T10:15:30Z", "status": 422,
"error": "Unprocessable Entity", "message": "Insufficient balance on account 1" }
6. Tests
• Unit tests for the transfer rules (at least the success case and two failure cases).
• At least one integration test that calls the transfer endpoint through the HTTP layer.
7. README
• How to build, run and test the application.
• Example requests (curl or a Postman/Bruno collection).
• Your assumptions and design decisions.
• What you would improve with more time.
Nice to have (only if the must-haves are done)
• Idempotency: POST /api/transfers accepts an Idempotency-Key header; repeating a request with the
same key does not create a second transfer.
• Concurrency: many parallel transfers from the same account never produce a negative balance or a wrong
total (ideally proven by a test).
• API documentation: OpenAPI / Swagger UI.
• Pagination for the transfer list.
• Dockerfile to run the service in a container
