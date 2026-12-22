# TDB Prasadam Backend

Java 21 · Spring Boot 3.5.16 · Maven Wrapper · PostgreSQL 17 · Flyway

A Spring Boot service for temple prasadam pre-orders, walk-in sales and daily inventory. The initial backend exposes service information, Swagger documentation and database health checks. It includes shared JSON error handling, request tracing and JPA audit support. The [feature roadmap](#planned-pull-requests) lists the planned business endpoints.

Spring MVC uses Java 21 virtual threads by default. Flyway owns schema changes and Hibernate validates the schema. The first startup creates the temple and identity tables. Sign-in endpoints are not available yet.

## Quick start

Use Docker Desktop or Docker Engine with Compose v2, a POSIX shell and OpenSSL. Docker builds the application with Java 21, so this path needs no local Java or Maven installation.

Start Docker and run these commands from the repository root.

```sh
./start-local.sh
curl -fsS http://127.0.0.1:8080/actuator/health/readiness
```

The script generates a private `.env` with a local database password once, builds the image and waits for both containers to become healthy. The first build downloads dependencies. Keep the same password while reusing the database volume. If 8080 is busy, run `API_PORT=8081 ./start-local.sh` and use port 8081 in the health URLs.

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
- `prod` disables Swagger and OpenAPI and requires explicit database connection settings. Use runtime secret management. Authentication and deployment hardening are future work. Keep this foundation local.
- `DB_POOL_SIZE` sets the maximum number of database connections per API instance (default 10). `SPRING_THREADS_VIRTUAL_ENABLED=false` selects platform threads.
- PostgreSQL connections allow 3 seconds for locks and 15 seconds per statement. The pool waits up to 5 seconds for a connection.
- Put versioned SQL scripts in `src/main/resources/db/migration`. Use the package layout below for new features.

## Backend package layout

All packages are under `src/main/java/com/tdb/prasadam`. Tests mirror the same layers in `src/test/java`.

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
| `identity` | Business module for accounts, temple roles, OTP challenges and refresh sessions |
| `catalogue` | Business module for temples, and later counters and items |

The layer packages above hold shared code. New features go in one package per business module, which keeps its own controllers, services, entities and repositories together.

For `GET /api/v1/status`, Spring injects `StatusServiceImpl` into the `StatusService` constructor parameter of `StatusController`. The service uses the configured clock to compute the business date and returns `ServiceInfo`. The controller wraps it with the request ID. This endpoint needs no database query. The request DTO, repository and mapper packages contain package documentation until the first feature uses them.

## Adding a backend feature

For example, put `ItemController`, `ItemService`, `Item` and `ItemRepository` in `catalogue` and inject the service through the controller constructor. Keep HTTP annotations in the controller. Place transactions on the service methods and expose DTOs instead of JPA entities. Add tests for the service rules separately from the controller tests.

Use `BaseEntity` for JPA records with generated identity, UTC creation and update times, and creator and editor fields. The auditor uses the servlet principal or falls back to `system`. Extend `VersionedEntity` when updates need optimistic locking. SQL migrations must declare the corresponding columns. Direct SQL writes must populate their own audit fields.

Return `ApiResponse.ok(data, requestId)` for successful operations. Throw `ResourceNotFoundException` for a missing record or `ConflictException` for a business conflict. Keep exception messages safe for clients. Unexpected errors return a generic message and are logged with the request ID.

## Repository checks

The [CI workflow](.github/workflows/ci.yml) runs the full integration suite and repeats the HTTP checks with platform threads and checks readiness after building and starting the Docker stack. Run the same Maven commands above and the quick start to reproduce these checks locally.

## Planned pull requests

| Branch | Scope |
| --- | --- |
| `feature/p1-items-orders` | Catalogue, orders and access control |
| `feature/p2-order-search` | Staff search, indexes, historical data and pagination |
| `feature/p3-smart-inventory` | Demand planning, allocations, reservations and concurrent order tests |
| `feature/p4-cancellation-reports` | Cancellations, collection, audit and IST reporting |

Create each branch from the latest `main` after the preceding PR merges. Add the PR link to its row, fill in the [PR template](.github/pull_request_template.md) and address at least one line-specific review comment before merging.
