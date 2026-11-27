# Payment Gateway

A Spring Boot service that lets merchants take card payments through an acquiring bank and look them up later. The bank is a Mountebank simulator.

## What it does

- `POST /api/v1/payment` processes a payment
  - Invalid request: `400` with status `Rejected` and the list of errors. The bank isn't called.
  - Valid request: sent to the bank, then `200` with status `Authorized` or `Declined`
  - Bank down or returning an error: `503`, nothing is stored
  - Optional `Idempotency-Key` header (1-255 characters) makes retries safe:
    - A retry with a used key returns the original payment with `Idempotent-Replayed: true`, without calling the bank
    - A retry while the first request is still running gets `409`
    - A blank or too-long key gets `400` with status `Rejected`
    - The key is freed after a `400` or `503`, so the client can retry with it
- `GET /api/v1/payment/{id}` returns a processed payment
  - `404` if it doesn't exist, `400` if the id isn't a UUID
- Responses only ever contain the last four card digits
- Payment counts by status and bank failures are exported to Prometheus

## Tech stack

- Java 17, Spring Boot 3.1.5 (Web, Validation, Actuator)
- Gradle 8.2.1 (wrapper included)
- Lombok
- Micrometer with Prometheus
- springdoc-openapi for Swagger UI
- JUnit 5, Mockito, AssertJ and MockMvc
- Cucumber 7 and Testcontainers for the acceptance tests
- Mountebank 2.8.1 as the bank simulator, run with Docker Compose

## Running locally

You need JDK 17 and Docker.

```bash
docker compose up -d   # bank simulator on port 8080
./gradlew start        # deletes build/, rebuilds, starts the gateway on port 8090 (local profile)
```

- API: http://localhost:8090/api/v1/payment
- Swagger UI: http://localhost:8090/swagger-ui/index.html
- Health and metrics: http://localhost:8091/actuator/health and `/actuator/prometheus`
- Stop with `Ctrl+C`, then `docker compose down`

If Gradle fails with `No matching variant of org.springframework.boot:spring-boot-gradle-plugin`, `JAVA_HOME` isn't pointing at JDK 17.

### Trying it out

Process a payment through the gateway, which calls the simulator:

```bash
curl -i -X POST http://localhost:8090/api/v1/payment \
  -H 'Content-Type: application/json' \
  -d '{"card_number":"2222405343248877","expiry_month":4,"expiry_year":2030,"currency":"GBP","amount":100,"cvv":"123"}'
```

- The last digit of the card number picks the bank's answer: `7` (odd) is `Authorized`, `8` (even) is `Declined`, `0` gives a `503`
- Copy the `id` from the response to fetch the payment:

```bash
curl -i http://localhost:8090/api/v1/payment/<id>
```

Retry a payment safely with an idempotency key:

```bash
curl -i -X POST http://localhost:8090/api/v1/payment \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: order-42' \
  -d '{"card_number":"2222405343248877","expiry_month":4,"expiry_year":2030,"currency":"GBP","amount":100,"cvv":"123"}'
```

- Run it twice. The second response has the same `id` and an `Idempotent-Replayed: true` header, and the bank isn't called again.
- Use a new key for each new payment. Keys expire after 24 hours, and the gateway forgets them on restart.

Call the simulator directly, bypassing the gateway:

```bash
curl -i -X POST http://localhost:8080/payments \
  -H 'Content-Type: application/json' \
  -d '{"card_number":"2222405343248877","expiry_date":"04/2030","currency":"GBP","amount":100,"cvv":"123"}'
```

## Configuration

- `application.yml`: shared settings. It has no bank URL and Swagger is off, so any real environment must set `ENDPOINTS_BANK_BASEURL` or the app won't start.
- `application-local.yml`: the `local` profile. Simulator URL, Swagger on, debug logging. `./gradlew start` and all the tests use it.

## Tests

| Command | What it runs |
|---|---|
| `./gradlew test` | Unit and Spring tests, no Docker needed. Always deletes `build/` and rebuilds first. |
| `./gradlew it-tests` | Cucumber scenarios, needs Docker. Always deletes `build/` and rebuilds first. |
| `./gradlew verify` | Everything. Always deletes `build/` and rebuilds first. |

- The acceptance tests start the gateway in the test JVM and the simulator in Docker, so nothing needs to be running first
- The simulator decides based on the card's last digit: odd authorizes, even declines, `0` returns a 503
- Cucumber report: `build/reports/tests/it-tests/index.html`
- Shared unit test data is in `TestConstants`

## Project layout

```
payment-gateway-api/     the service
  controller/            REST endpoints
  service/               payment processing
  validation/            expiry date check (other rules are annotations on PaymentRequest)
  bank/                  acquiring bank client
  repository/            in-memory payment and idempotency key stores
  exception/             error handling
  metrics/               Prometheus counters
  configuration/         RestTemplate, Clock and bank endpoint
payment-gateway-it/      Cucumber features, steps and test setup
imposters/               simulator rules
docker-compose.yml       bank simulator
Dockerfile               image for deployment (not used locally)
```

## Assumptions

- Only `GBP`, `USD` and `EUR` are accepted, in upper case
- The expiry date must be after the current month, using the server's time zone
- Amounts are whole numbers in minor units, so `10.5` is rejected. Zero and negative amounts are allowed because the requirements don't rule them out.
- Card number and CVV are digits only and kept as strings, so leading zeros survive
- Validation errors come back sorted. A blank field gets both the "required" and the format error.
- Rejected payments aren't stored
- Any bank error, timeout or connection failure becomes a `503`. A `400` from the bank counts too, since it means we sent something wrong.
- Payment ids are random UUIDs. The bank's authorization code isn't kept.
- JSON fields are `snake_case` in both requests and responses
- Idempotency keys expire 24 hours after first use. Requests without a key aren't deduplicated.

## Limitations

- Payments are kept in memory, so they're lost on restart and not shared between instances
- No authentication, and payments aren't tied to a merchant. Anyone with an id can read a payment.
- Idempotency keys aren't checked against the request body. Reusing a key for a different payment returns the first payment, and the second one is never sent to the bank.
- A key is freed after any `503`, including a bank timeout. If the bank processed the payment before timing out, a retry with the same key charges the card again.
- Failed bank calls aren't retried, and they time out after 10 seconds
- Actuator on port 8091 has no authentication and shouldn't be exposed publicly
