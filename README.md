# practice-bank

A small Spring Boot microservice that manages bank accounts and moves money between them.
Money is never created or lost: every transfer runs in one database transaction with row locks on both accounts.

**Stack:** Java 17+, Spring Boot 3.5, Spring Web, Spring Data JPA, Bean Validation, in-memory H2, Maven (wrapper included).

## Build, run, test

No Maven installation is needed; the wrapper downloads it.

```bash
./mvnw spring-boot:run      # start on http://localhost:8080  (Windows: mvnw.cmd spring-boot:run)
./mvnw test                 # run all tests
./mvnw package              # build target/practice-bank-0.0.1-SNAPSHOT.jar
java -jar target/practice-bank-0.0.1-SNAPSHOT.jar
```

Data lives in memory and is lost when the application stops.

### Seed data

On every start, [`data.sql`](src/main/resources/data.sql) creates four demo accounts:

| id | owner        | currency | balance   |
|----|--------------|----------|-----------|
| 1  | Anna Kovacs  | EUR      | 1000.00   |
| 2  | Bela Nagy    | EUR      | 500.00    |
| 3  | Csilla Szabo | HUF      | 250000.00 |
| 4  | David Smith  | USD      | 0.00      |

### Bruno collection

The [`bruno/`](bruno) folder is a [Bruno](https://www.usebruno.com/) collection with a request for every endpoint,
covering the success paths and the error cases (400 / 404 / 422). Each request has tests that check the status code
and the error body shape.

1. In Bruno: **Open Collection** → select the `bruno` folder.
2. Select the **local** environment (top right), which sets `baseUrl` to `http://localhost:8080`.
3. Start the app and send requests one by one, or right-click the collection → **Run** to run them all.
   The requests use the seeded accounts, so restart the app before a full run to start from the seed data again.

## API

| Method | Path                           | Success          | Errors        |
|--------|--------------------------------|------------------|---------------|
| POST   | `/api/accounts`                | 201 + `Location` | 400           |
| GET    | `/api/accounts/{id}`           | 200              | 400, 404      |
| GET    | `/api/accounts/{id}/transfers` | 200 (newest first) | 400, 404    |
| POST   | `/api/transfers`               | 201              | 400, 404, 422 |

### Example requests

```bash
# Create two accounts
curl -i -H "Content-Type: application/json" \
  -d '{"ownerName":"Anna Kovacs","currency":"EUR","initialBalance":1000.00}' \
  http://localhost:8080/api/accounts
curl -i -H "Content-Type: application/json" \
  -d '{"ownerName":"Bela Nagy","currency":"EUR","initialBalance":0}' \
  http://localhost:8080/api/accounts

# Get an account
curl -i http://localhost:8080/api/accounts/1

# Transfer money
curl -i -H "Content-Type: application/json" \
  -d '{"sourceAccountId":1,"targetAccountId":2,"amount":250.50}' \
  http://localhost:8080/api/transfers

# List an account's transfers (newest first)
curl -i http://localhost:8080/api/accounts/1/transfers

# Insufficient balance -> 422
curl -i -H "Content-Type: application/json" \
  -d '{"sourceAccountId":1,"targetAccountId":2,"amount":5000}' \
  http://localhost:8080/api/transfers
```

Example responses:

```json
{"id":1,"ownerName":"Anna Kovacs","currency":"EUR","balance":1000.00,"createdAt":"2026-11-30T17:11:32.950310200Z"}
{"id":1,"sourceAccountId":1,"targetAccountId":2,"amount":250.50,"currency":"EUR","createdAt":"2026-11-30T17:11:33.521433500Z"}
{"timestamp":"2026-11-30T17:11:33.680826400Z","status":422,"error":"Unprocessable Entity","message":"Insufficient balance on account 1"}
```

## Error handling

Every error, including framework errors (bad JSON, wrong path variable type, unknown URL), returns the same JSON body:
`timestamp`, `status`, `error`, `message`. This is done in one place, `GlobalExceptionHandler`.

| Status | When | Why this code |
|--------|------|---------------|
| **400 Bad Request** | Bean validation fails (missing/blank `ownerName`, currency not `[A-Z]{3}`, negative balance, amount ≤ 0 or more than 2 decimals), unknown ISO 4217 currency, source = target, malformed JSON, non-numeric id | The request is wrong on its own; the client must fix it, and retrying it will never succeed. |
| **404 Not Found** | Account in the path or in the transfer body does not exist | The referenced resource does not exist. Using 404 for body references too keeps "account X not found" one consistent error for callers. |
| **422 Unprocessable Entity** | Insufficient balance, currency mismatch | The request is valid, but the current state of the data does not allow it. The same request could succeed later (e.g. after a deposit), so it is separated from 400. |
| **405 / 415** | Wrong HTTP method / content type | Standard HTTP semantics. |
| **500 Internal Server Error** | Anything unexpected | Logged on the server; the client gets a generic message so no internals leak. |

## Design decisions and assumptions

- **Structure:** packages by feature (`account`, `transfer`) plus `error`; each feature has controller → service → repository.
  Controllers only map HTTP to DTOs (Java records); business rules (including `withdraw`/`deposit`) live in the services;
  entities only hold data; JPA entities are never exposed directly. Repositories use Spring Data derived query methods
  (e.g. `findWithLockById`) instead of hand-written JPQL.
- **Money:** `BigDecimal` everywhere (never `double`), stored as `DECIMAL(19,2)`. Amounts with more than 2 decimal places are
  rejected (400), not rounded, so the service never silently changes a value. Balances are serialized as plain numbers (`250.50`).
- **Atomicity:** `TransferService.transfer` is `@Transactional`; all rules are checked before any balance changes, and any
  exception rolls back the whole transaction, so both balances change together or neither does.
- **Concurrency:** both accounts are loaded with `SELECT ... FOR UPDATE` (pessimistic write lock), always in ascending id
  order so that opposite transfers (A→B and B→A) cannot deadlock. `TransferConcurrencyTest` proves that 50 parallel
  transfers from one account never overdraw it and that the total amount of money is preserved.
- **Currency:** must be an upper-case ISO 4217 code known to `java.util.Currency` that is actual money. ISO 4217 also
  lists codes that are not money, such as `XXX` (no currency), `XTS` (testing), `XAU` (gold) and `XDR`. These have no
  minor unit (`getDefaultFractionDigits() == -1`), so they are rejected with 400. Transfers require both accounts
  to have the same currency; the transfer stores the currency of the accounts. All currencies are assumed to allow 2 decimals
  (e.g. JPY's 0-decimal rule is not enforced).
- **Transfer ordering:** "newest first" is `createdAt desc`, with `id desc` as a tie-breaker for transfers in the same instant.
- **Ids** are database-generated `Long`s. Transfers reference accounts by id only (no JPA relationship), which keeps the
  transfer record immutable and simple.
- Accounts are never updated or deleted through the API; balances change only via transfers.

## Tests

- `TransferServiceTest` – unit tests (Mockito) for the transfer rules: success, whole balance, insufficient balance,
  currency mismatch, same account, unknown account. Failure tests also check that no balance changed and nothing was saved.
- `TransferApiIntegrationTest` – full Spring context + MockMvc through the HTTP layer against H2: successful transfers and
  listing order, 422 with unchanged balances, 400 for 3 decimals and invalid account input, 404 cases.
- `TransferConcurrencyTest` – parallel transfers: no overdraft, no lost money, no deadlock.

## Nice-to-haves: status

| Item | Status |
|------|--------|
| Concurrency safety + test | Done |
| Idempotency-Key | Not done |
| OpenAPI / Swagger UI | Not done |
| Pagination of transfer list | Not done |
| Dockerfile | Not done |

## What I would improve with more time

- **Idempotency:** store the `Idempotency-Key` header with a unique constraint on the transfer; on a repeat, return the
  stored transfer instead of creating a new one (and reject a reused key with a different body).
- **Pagination** for `GET /api/accounts/{id}/transfers` (`page`/`size`, Spring Data `Pageable`).
- **OpenAPI docs** with springdoc-openapi and a **Dockerfile**.
- Database migrations (Flyway) instead of `ddl-auto`, and a real database (PostgreSQL) for production.
- Respect each currency's minor units (e.g. 0 decimals for JPY, HUF in cash).
- Reject withdrawn historic currencies (e.g. DEM), which `java.util.Currency` still accepts; this needs an allow-list.
- A `Clock` bean for timestamps to make time-dependent tests deterministic.
- Structured error codes (e.g. `"code": "INSUFFICIENT_BALANCE"`) so calling services do not have to parse messages.
