# Payment Gateway

A Spring Boot API that lets a merchant process a card payment through an acquiring bank and retrieve previous payments. The bank is simulated with Mountebank.

## Requirements

- JDK 17
- Docker

## Running locally

Run the simulator and the gateway in two separate terminals, since both keep running in the foreground.

1. Start Docker Desktop, then start the bank simulator. It listens on port 8080.
   ```bash
   docker compose up
   ```
2. Start the gateway. It listens on port 8090.
   ```bash
   ./gradlew bootRun
   ```
3. Open the API documentation at http://localhost:8090/swagger-ui/index.html, or try a payment:
   ```bash
   curl -i -X POST http://localhost:8090/payments \
     -H "Content-Type: application/json" \
     -d '{"card_number":"2222405343248871","expiry_month":4,"expiry_year":2027,"currency":"GBP","amount":1050,"cvv":"123"}'
   ```

To stop, press `Ctrl+C` in each terminal, then remove the simulator container:
```bash
docker compose down
```

## Running the tests

```bash
./gradlew test
```

## API

| Method | Path | Success | Description |
|---|---|---|---|
| `POST` | `/payments` | `201 Created` | Process a card payment |
| `GET` | `/payments/{id}` | `200 OK` | Retrieve a previously processed payment |

### Outcomes

| Situation | Status | Body |
|---|---|---|
| Bank authorises the payment | `201` | `PaymentResponse` with `"status": "Authorized"` |
| Bank declines the payment | `201` | `PaymentResponse` with `"status": "Declined"` |
| Invalid request (fails validation or is malformed JSON) | `400` | `"status": "Rejected"` and a list of every error. The bank is not called |
| Bank unavailable (error status, timeout, unreachable) | `502` | Error message. Nothing is stored |
| Unknown payment id | `404` | Error message |

### Example

Request:
```json
POST /payments
{
  "card_number": "2222405343248871",
  "expiry_month": 4,
  "expiry_year": 2027,
  "currency": "GBP",
  "amount": 1050,
  "cvv": "123"
}
```

Response (`201 Created`):
```json
{
  "id": "3f2b8c1e-5a47-4d0e-9b61-7c2a4e8d1f90",
  "status": "Authorized",
  "card_number_last_four": "8871",
  "expiry_month": 4,
  "expiry_year": 2027,
  "currency": "GBP",
  "amount": 1050
}
```

Rejected request (`400 Bad Request`):
```json
{
  "status": "Rejected",
  "errors": [
    "card_number must be 14-19 digits",
    "currency must be one of GBP, USD or EUR"
  ]
}
```

## Bank simulator behaviour

The simulator's response depends on the last digit of the card number:

| Last digit | Response |
|---|---|
| 1, 3, 5, 7, 9 | Authorized |
| 2, 4, 6, 8 | Declined |
| 0 | 503 Service Unavailable |

A request with a missing field gets `400 Bad Request`. The gateway's own validation means this never happens in practice.

## Project structure

- `controller` - REST endpoints
- `service` - payment processing: call the bank, map the result, store it
- `client` - acquiring bank client and the bank's request and response formats
- `repository` - in-memory payment store
- `model` - merchant-facing request and response
- `exception` - error handling (400 Rejected, 404, 502)
- `imposters/` - bank simulator configuration (provided, unchanged)
- `docker-compose.yml` - runs the bank simulator

## Design decisions and assumptions

### Request validation

Validation uses Bean Validation annotations on `PaymentRequest`. A request that fails any rule is **Rejected** and never reaches the bank.

- **Card number and CVV are Strings, not numbers.** A number would drop leading zeros (a CVV of `041` would become `41` and fail the length check), so both stay exactly as the merchant sent them.
- **Sensitive data stays out of logs.** `toString()` shows only the last four digits of the card number and leaves the CVV out completely.
- **Numeric fields are `Integer`, not `int`.** A missing field stays `null` and gets a clear "is required" error, instead of silently defaulting to `0`.
- **Each rule reports its own error.** Bean Validation runs every constraint, even after one has failed. The cross-field expiry check therefore steps aside when the month or year is missing or out of range, and `@NotNull`, `@Min` and `@Max` report those cases. This also stops `YearMonth.of` from throwing and causing a 500.
- **All errors are returned at once**, so a merchant can fix every problem in one go.

### Payment processing and bank integration

1. The controller validates the request (`@Valid`). Invalid requests stop here with `400 Rejected`.
2. The service translates it into the bank's format and calls the bank through `BankClient`.
3. The bank's answer is mapped to **Authorized** or **Declined**.
4. The payment is stored with a new id and only the last four card digits, then returned.

- **The bank has its own request and response records** (`BankPaymentRequest`, `BankPaymentResponse`). A gateway translates between merchants and banks, so a change in the bank's API (field names, the `MM/YYYY` expiry format) does not change the merchant's API.
- **The bank URL is configuration** (`bank.url` in `application.properties`), not hard-coded.
- **Bank calls time out after 10 seconds** (connect and read), so a slow bank cannot hold requests open indefinitely.
- **A bank failure returns `502 Bad Gateway`, not Rejected.** The merchant's request was valid; the failure is upstream. Any error status, timeout, unreachable bank or empty reply is treated this way.
- **Only payments that reached the bank are stored.** Rejected requests and bank failures have no outcome, so they are not stored and cannot be retrieved.

### Payment response

`PaymentResponse` is returned for payments that were sent to the acquiring bank, by both `POST` and `GET`.

- **JSON uses snake_case throughout** (`card_number_last_four`, `expiry_month`, `expiry_year`), matching the request and the acquiring bank's API.
- **The payment id is a random `UUID`**, generated by the gateway. It is hard to guess, which reduces the risk of enumerating other payments, and it needs no database sequence. It is not access control: a production system would also check that the payment belongs to the authenticated merchant. The bank's `authorization_code` is not used as the id, because declined payments don't get one.
- **Status is Authorized or Declined.** The service sets it from the bank's answer. Rejected requests never reach the bank, so they get a separate `400` response instead.
- **Only the last four card digits are returned, as a String.** The full card number is never returned, and a String keeps leading zeros (a card ending in `0042` returns `"0042"`, not `42`). `toString()` masks it as `****0042`.
- **Amount is an integer in minor units** (`1050` = 10.50). This is the industry standard for payment APIs and avoids floating-point rounding problems entirely.
- **The response has no validation annotations.** It is built by the gateway itself, not received from a client, and Spring does not validate responses. Its correctness is covered by tests of the service instead.

### Error handling and logging

- **Rejected requests use their own response** (`RejectedPaymentResponse`) with `"status": "Rejected"`, so merchants handle all three outcomes from the brief through the same `status` field.
- **Malformed JSON** (invalid syntax, wrong types such as `"amount": "abc"`) is also Rejected. The parser's message is not echoed back, because it can contain parts of the request body.
- **Card data never appears in logs or error responses.** Only constraint messages, payment ids and statuses are logged.
- **Log levels follow one rule:** `INFO` for client mistakes (unknown id, rejected request), `WARN` for upstream problems (bank unavailable), `ERROR` only for bugs in the gateway, so an alert on `ERROR` means something is actually broken.

### Model classes

- **One request class and one response class:** `PaymentRequest` and `PaymentResponse`.
- **Models are Java records.** Less boilerplate, and a stored `PaymentResponse` is immutable, so it cannot be changed after it is saved.
- **A single response class serves both endpoints.** The brief says retrieving a payment returns the same fields as processing one, so the template's separate `GetPaymentResponse` (an unused, identical copy of the POST response) was removed. Keeping two copies in sync would add duplication and risk the two drifting apart.
- **The `Post` prefix was dropped from both names**, because the response is now used by POST and GET, and neither class is tied to one HTTP method.

### Storage

- **Payments are kept in memory**, as the brief allows. Nothing survives a restart.
- **The store is a `ConcurrentHashMap`, not a `HashMap`.** Spring creates one shared `PaymentsRepository` for the whole application, and the web server handles each request on its own thread, so several requests can read and write the map at the same time. A plain `HashMap` is not thread-safe and can lose writes or corrupt its internal state under concurrent access. `ConcurrentHashMap` makes each read and write safe without extra locking.
- **In production this would be a database**, which also gives durability and lets several gateway instances share the same payments.

### Testing approach

- **Validation rules** are unit-tested directly with a `Validator` (no Spring context), focusing on boundaries: 13 vs 14 and 19 vs 20 card digits, months 0, 1, 12 and 13, a card expiring this month, a CVV with a leading zero.
- **The service** is unit-tested with a mocked bank: Authorized, Declined, and a bank failure that stores nothing. It also checks the exact format sent to the bank.
- **The controller** is tested over HTTP with MockMvc and a mocked bank: `201` with a round trip through `GET`, `400 Rejected` with the bank never called, malformed JSON, `502`, and `404`. A test also checks the full card number and CVV never appear in the response.
- The full flow was checked manually against the real bank simulator.

### Assumptions

- **Amount must be greater than zero.** The brief only says it is required. A zero or negative payment makes no sense, so `@Positive` rejects it.
- **Supported currencies are GBP, USD and EUR.** The brief asks for no more than three ISO 4217 codes.
- **Expiry must be strictly after the current month.** This follows the brief's wording ("in the future"), so a card that expires this month is rejected. Real cards are valid until the end of their expiry month, so a production system would accept the current month.

## Next steps

Deliberately left out to keep the solution focused, but what a production gateway would need:

- **Idempotency keys**, so a merchant can safely retry a request after a timeout without being charged twice.
- **Persistence** in a database, so payments survive restarts and several instances can share them.
- **Merchant authentication**, and limiting `GET` to a merchant's own payments.
- **Resilience on the bank call:** retries with backoff for safe cases, and a circuit breaker.
- **Observability:** metrics (payments by status, bank error rate, bank latency), tracing with a correlation id passed to the bank, structured JSON logs, and a health endpoint.
- **Packaging:** a Dockerfile for the gateway, so one `docker compose up` starts everything; deployment with health probes.
- **API versioning** (`/v1/payments`) and a `Location` header on `201`.
- **Code:** extract the duplicated last-four masking into one helper; inject a `Clock` so the expiry rule can be tested at a fixed date.
- **Upgrade Spring Boot** (3.1.5 is out of support and has known vulnerabilities), which also lifts the JDK 22 limit.
