# TDB Prasadam Backend

Java 21 · Spring Boot 3.5.16 · Maven Wrapper · PostgreSQL 17 · Flyway

A Spring Boot service for temple prasadam pre-orders, walk-in sales and daily inventory. It manages a temple's prasadam items and takes pre-orders. It includes shared JSON error handling, request tracing and JPA audit support. The [feature roadmap](#planned-pull-requests) lists the planned work.

Spring MVC uses Java 21 virtual threads by default. Flyway owns schema changes and Hibernate validates the schema. The first startup creates the tables, and the `local` profile adds sample data for Sabarimala. Sign-in endpoints are not available yet.

## Quick start

Use Docker Desktop or Docker Engine with Compose v2, a POSIX shell and OpenSSL. Docker builds the application with Java 21, so this path needs no local Java or Maven installation.

Start Docker and run these commands from the repository root.

```sh
./start-local.sh
curl -fsS http://127.0.0.1:8080/actuator/health/readiness
```

The script generates a private `.env` with a local database password once, builds the image and waits for both containers to become healthy. The first build downloads dependencies. Keep the same password while reusing the database volume. All traffic goes through the gateway on port 8080. The API itself is not published. If 8080 is busy, run `GATEWAY_PORT=8081 ./start-local.sh` and use port 8081 in the health URLs.

For manual configuration, set a nonempty `DB_PASSWORD` using [the example](.env.example) as a guide. Keep the generated file private.

Open [readiness](http://127.0.0.1:8080/actuator/health/readiness) to check the API and database. The expected result is `{"status":"UP"}`. The [liveness probe](http://127.0.0.1:8080/actuator/health/liveness) checks the application independently. The application is API-only. Use the links below instead of the root URL.

## Try the API

| Local URL | Purpose |
| --- | --- |
| [Swagger UI](http://127.0.0.1:8080/swagger-ui/index.html) | Use **Try it out** on the status operation |
| [OpenAPI JSON](http://127.0.0.1:8080/v3/api-docs) | Import the contract into an HTTP client |
| [Service information](http://127.0.0.1:8080/api/v1/status) | Read the current business date in Asia/Kolkata |

Run both requests to see the success and error formats.

```sh
curl -i http://127.0.0.1:8080/api/v1/status
curl -i http://127.0.0.1:8080/api/v1/missing
```

The server generates a unique `X-Request-ID` per request. Look up the matching `requestId` in the response and logs. API timestamps use UTC. Successful application responses carry a `data` field. Errors contain an HTTP status, stable code, message and an `errors` object keyed by field name. Actuator and OpenAPI use their own native formats.

## Items and orders

All routes start with `/api/v1/temples/{templeId}`. On a fresh local database, Sabarimala is temple 1, Aravana (₹100) is item 1 and Appam (₹50) is item 2.

| Route | Purpose |
| --- | --- |
| `POST /items` | Add an item with a name, price, optional daily limit and optional active flag |
| `GET /items` | List items, including inactive ones |
| `PATCH /items/{itemId}` | Change the name, price, daily limit or active flag |
| `DELETE /items/{itemId}/daily-limit` | Make the item unlimited |
| `POST /orders` | Place an order |
| `GET /orders` | Search orders by collection date, status and phone |
| `GET /orders/{orderId}` | Get an order |

```sh
API=http://127.0.0.1:8080/api/v1/temples/1
DAY=$(TZ=Asia/Kolkata date +%F)
curl -s $API/items

# 2 Aravana + 1 Appam: 201 with a total of 250.00
curl -i -X POST $API/orders -H 'Content-Type: application/json' -d '{
  "devoteeName": "Lakshmi Nair", "phone": "9876543210",
  "collectionDate": "'$DAY'", "counterCode": "PAMBA",
  "lines": [{"itemId": 1, "quantity": 2}, {"itemId": 2, "quantity": 1}]}'

# Deactivate Appam and order it again: 422 ITEM_NOT_AVAILABLE
curl -s -X PATCH $API/items/2 -H 'Content-Type: application/json' -d '{"active": false}'
curl -i -X POST $API/orders -H 'Content-Type: application/json' -d '{
  "devoteeName": "Lakshmi Nair", "phone": "9876543210",
  "collectionDate": "'$DAY'", "counterCode": "PAMBA",
  "lines": [{"itemId": 2, "quantity": 1}]}'
```

- The server calculates totals from its own prices. Each line keeps the item name and price at purchase.
- Phone numbers must be Indian mobiles and are stored as `+91` followed by 10 digits.
- The collection date runs from today in India to one year ahead.
- Repeated items in an order are combined. An order has at most 50 lines of 1 to 1,000 units each.
- Orders are confirmed immediately. There are no payments or duplicate-submission checks yet.
- Temples and counters have no API yet. Outside the `local` profile, add them with SQL.

## Order search

`GET /api/v1/temples/{templeId}/orders` lists a temple's orders, newest first. All parameters are optional and filters combine.

| Parameter | Meaning |
| --- | --- |
| `collectionDate` | Collection date, such as `2026-12-28` |
| `status` | `CONFIRMED`, `COLLECTED` or `CANCELLED` |
| `phone` | The devotee's full number, with or without `+91` |
| `page`, `size` | Page from 1 and size up to 100. Defaults are 1 and 20 |
| `beforeId` | The `nextBeforeId` of the previous page. Use it instead of `page` |

```sh
API=http://127.0.0.1:8080/api/v1/temples/1
curl -s "$API/orders?phone=9876543210"
curl -s "$API/orders?status=CONFIRMED&size=20&page=1"
```

- `page=2` is fine for a list that is not changing. While orders are coming in, send `beforeId` instead. It continues exactly after the last order shown, so new orders and status changes cause no repeats or gaps.
- `hasNext` says whether another page follows. There is no total, because counting would read every matching order.
- Orders cannot be marked collected or cancelled through the API yet.

`V4` adds one index per search. Each query below was run on PostgreSQL 16 with 500,000 orders, first page of 20.

| Search | Before | After | Index used |
| --- | --- | --- | --- |
| Phone | 35.8 ms, table scan | 0.3 ms | `orders_temple_phone` |
| Collection date | 35.9 ms | 0.3 ms | `orders_temple_date` |
| Date and status | 32.4 ms, table scan | 0.3 ms | `orders_temple_date` |
| Status with no matches | 65.0 ms | 0.1 ms | `orders_temple_status` |
| All orders of a small temple | 31.2 ms, table scan | 0.2 ms | `orders_temple_newest` |

A separate date and status index was tried and dropped, because it saved almost nothing over the date index. Very deep pages are slower, since PostgreSQL steps over the earlier rows: page 10,000 took about 110 ms. `beforeId` stays fast at any depth.

## Daily limits

An item can have a daily limit, such as 500 tins of Aravana. It applies to every collection date separately and is shared by all orders for that date, whichever counter they are for. A single date can have its own limit instead, for example a higher one for a festival. The routes start with `/api/v1/temples/{templeId}`.

| Route | Purpose |
| --- | --- |
| `PATCH /items/{itemId}` with `dailyLimit` | Set the item's limit for every date |
| `DELETE /items/{itemId}/daily-limit` | Make the item unlimited |
| `PUT /inventory/{itemId}/{date}/limit` | Give one date its own limit |
| `DELETE /inventory/{itemId}/{date}/limit` | Return the date to the item's limit |
| `GET /inventory?date=2026-12-28` | Show the limit, booked and available units of every item |

```sh
API=http://127.0.0.1:8080/api/v1/temples/1
DAY=$(TZ=Asia/Kolkata date +%F)
curl -s -X PATCH $API/items/1 -H 'Content-Type: application/json' -d '{"dailyLimit": 5}'
curl -s "$API/inventory?date=$DAY"
```

- An item without a limit is **unlimited**. Its bookings are still counted. A limit of zero closes sales.
- Item and limit requests reject unknown fields and blank numbers, so a misspelt limit cannot leave an item unlimited by accident. To remove a limit, use the `DELETE` route. In a `PATCH`, `null` leaves it unchanged.
- An order that does not fit returns 409 `INSUFFICIENT_STOCK` with the units left, and nothing is saved.
- Lowering the item's limit never cancels orders. Dates already above it take no new ones.
- A date's own limit cannot go below the units already booked (409 `LIMIT_BELOW_BOOKED`).
- One SQL statement checks and books each item, inside the order's transaction. Items are locked in ID order to avoid deadlocks. For a date with its own limit, a database check also blocks overselling.
- An order that waits over 3 seconds for a locked row, or 5 seconds for a database connection, returns 503 `BUSY`. Nothing is saved, so it is safe to retry.
- Walk-in and emergency shares, production, payment holds and cancellation are not built yet.

## Inspect or stop the stack

```sh
docker compose ps
docker compose logs --tail=50 api
docker compose down
```

Stopping the stack preserves the named database volume. Only the API is published on localhost. PostgreSQL stays private to the Compose network.

## Develop and test

Use JDK 21 locally. On macOS, select it for the current shell with the following commands.

```sh
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
export PATH="$JAVA_HOME/bin:$PATH"
./mvnw -v
./mvnw verify
./mvnw -Dspring.threads.virtual.enabled=false -Dtest=PrasadamApplicationTest test
```

The tests need a running Docker engine. Testcontainers starts isolated PostgreSQL instances and Spring Boot serves HTTP on random ports. Tests cover real thread dispatch, Flyway startup, PostgreSQL timeouts, audit persistence, request IDs, error handling and documentation visibility. Test-only endpoints and the audit probe table are absent from the packaged application.

For direct IDE development, import `pom.xml` with JDK 21 and run `com.tdb.prasadam.PrasadamApplication`. Set `SPRING_PROFILES_ACTIVE=local`. The local profile expects a reachable PostgreSQL database. Set `DB_URL`, `DB_USER` and `DB_PASSWORD` in the run configuration. The local defaults for URL and user are `jdbc:postgresql://localhost:5432/prasadam` and `prasadam`. The Compose database has no host port. Use the Docker startup command above for the self-contained stack.

## Configuration

- No profile is active by default, so a deployment cannot fall back to local settings. Startup fails until one is chosen. Compose selects `local` and injects database settings from its service configuration.
- `test` uses the database container supplied by the integration test.
- `prod` disables Swagger and OpenAPI and requires explicit database connection settings. Use runtime secret management. Authentication and deployment hardening are future work. Without sign-in, anyone who can reach the API can change items and read orders, so keep it local.
- `DB_POOL_SIZE` sets the maximum number of database connections per API instance (default 10). `SPRING_THREADS_VIRTUAL_ENABLED=false` selects platform threads.
- PostgreSQL connections allow 3 seconds for locks and 15 seconds per statement. The pool waits up to 5 seconds for a connection.
- Put versioned SQL scripts in `src/main/resources/db/migration`. Use the package layout below for new features.

## Backend package layout

All packages are under `src/main/java/com/tdb/prasadam`. Unit tests mirror the same layers in `src/test/java`. Tests that start the whole application sit at the root of the test package.

| Package | Responsibility |
| --- | --- |
| `controller` | Map HTTP requests, validate inputs and wrap service results |
| `dto.request` | Define accepted request fields and constraints |
| `dto.response` | Define response records, including `ServiceInfo`, `ApiResponse` and `ErrorResponse` |
| `service` | Declare service interfaces consumed by controllers |
| `service.impl` | Implement business rules and transaction boundaries in Spring services |
| `repository` | Define Spring Data repositories and persistence queries |
| `entity` | Map database records, shared audit fields and optional versions |
| `mapper` | Convert between entities and DTOs |
| `exception` | Handle business and HTTP failures consistently |
| `filter` | Generate and propagate request IDs |
| `config` | Configure JSON, JPA auditing, OpenAPI and the business clock |
| `util` | Shared rules for names and phone numbers |

```text
com.tdb.prasadam
├── controller      ItemController, OrderController, InventoryController, StatusController
├── dto
│   ├── request     CreateItemRequest, UpdateItemRequest, PlaceOrderRequest, SetLimitRequest, OrderSearchRequest
│   └── response    ItemResponse, OrderResponse, StockResponse, ApiResponse, ErrorResponse, ServiceInfo
├── service         ItemService, OrderService, InventoryService, StatusService (interfaces)
│   └── impl        ItemServiceImpl, OrderServiceImpl, InventoryServiceImpl, StatusServiceImpl, BookingWindow
├── repository      One repository per table that the services use
├── entity          Temple, Counter, Item, PrasadamOrder, OrderLine, Account, RoleAssignment and others
├── mapper          ItemMapper, OrderMapper
├── exception       Business exceptions and GlobalExceptionHandler
├── filter          RequestIdFilter
├── util            Names, PhoneNumbers
└── config          JSON, JPA auditing, OpenAPI and time
```

A request flows from controller to service interface, service implementation, repository and database. Controllers never call repositories, and entities never leave the service layer.

For `GET /api/v1/status`, Spring injects `StatusServiceImpl` into the `StatusService` constructor parameter of `StatusController`. The service uses the configured clock to compute the business date and returns `ServiceInfo`. The controller wraps it with the request ID. This endpoint needs no database query.

## Adding a backend feature

For example, define `ItemService` in `service`, implement it in `service.impl.ItemServiceImpl` and inject the interface through the `ItemController` constructor. Keep HTTP annotations in the controller. Place transactions on the implementation methods and expose DTOs instead of JPA entities. Add tests for the service rules separately from the controller tests.

Use `BaseEntity` for JPA records with generated identity, UTC creation and update times, and creator and editor fields. The auditor uses the servlet principal or falls back to `system`. Extend `VersionedEntity` when updates need optimistic locking. SQL migrations must declare the corresponding columns. Direct SQL writes must populate their own audit fields.

Return `ApiResponse.ok(data, requestId)` for successful operations. Throw `ResourceNotFoundException` for a missing record or `ConflictException` for a business conflict. Keep exception messages safe for clients. Unexpected errors return a generic message and are logged with the request ID.

## Repository checks

The [CI workflow](.github/workflows/ci.yml) runs the full integration suite and repeats the HTTP checks with platform threads and checks readiness after building and starting the Docker stack. Run the same Maven commands above and the quick start to reproduce these checks locally.

## Planned pull requests

| Branch | Scope |
| --- | --- |
| `feature/p1-items` | Items and orders |
| To be decided | Sign-in and access control |
| `feature/p2-ordersearch` | Staff search, indexes and pagination |
| `feature/p3-daily-limits` | Optional daily limit per item, safe under simultaneous orders |
| To be decided | Demand planning, walk-in and emergency shares, payment holds |
| `feature/p4-cancellation-reports` | Cancellations, collection, audit and IST reporting |

Create each branch from the latest `main` after the preceding PR merges. Add the PR link to its row, fill in the [PR template](.github/pull_request_template.md) and address at least one line-specific review comment before merging.
