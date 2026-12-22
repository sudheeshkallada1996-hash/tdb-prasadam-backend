# Prasadam backend

Java 21 · Spring Boot 3.5.16 · Maven Wrapper · PostgreSQL 17 · Flyway

The initial application serves health probes and connects to PostgreSQL. Spring MVC uses virtual threads by default. Flyway owns schema changes and Hibernate validates the schema. The first startup creates the Flyway history table. A message that no migrations were found is expected until PR 1.

## Run with Docker Desktop

Start Docker Desktop. In the project directory, run the following command.

```sh
./start-local.sh
```

The script generates a private `.env` with a local database password once, builds the image and waits for both containers to become healthy. The first build downloads dependencies. Keep the same password while reusing the database volume. If 8080 is busy, run `API_PORT=8081 ./start-local.sh`.

Open [readiness](http://127.0.0.1:8080/actuator/health/readiness) to check the API and database. The expected result is `{"status":"UP"}`. The [liveness probe](http://127.0.0.1:8080/actuator/health/liveness) checks the application independently. The root URL has no web page yet.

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

The tests need a running Docker engine. Testcontainers starts a separate PostgreSQL instance and Spring Boot serves HTTP on a random port. The test-only thread probe checks the actual HTTP request thread in either mode.

For direct IDE development, import `pom.xml` with JDK 21 and run `com.tdb.prasadam.PrasadamApplication`. The local profile expects a reachable PostgreSQL database. Set `DB_URL`, `DB_USER` and `DB_PASSWORD` in the run configuration. The local defaults for URL and user are `jdbc:postgresql://localhost:5432/prasadam` and `prasadam`. The Compose database has no host port. Use the Docker startup command above for the self-contained stack.

## Configuration

- `local` is the default. Compose injects database settings from its service configuration.
- `test` uses the database container supplied by the integration test.
- `prod` requires explicit database connection settings. Use runtime secret management. Authentication and deployment hardening are future work. Keep this foundation local.
- `DB_POOL_SIZE` sets the maximum number of database connections per API instance (default 10). `SPRING_THREADS_VIRTUAL_ENABLED=false` selects platform threads.
- Put versioned SQL scripts in `src/main/resources/db/migration`. Add business packages under `com.tdb.prasadam` as features arrive.

## Planned pull requests

| Branch | Scope |
| --- | --- |
| `feature/p1-items-orders` | Catalogue, orders, access control and first React screens |
| `feature/p2-order-search` | Staff search, indexes, historical data and pagination |
| `feature/p3-smart-inventory` | Demand planning, allocations, reservations and concurrent order tests |
| `feature/p4-cancellation-reports` | Cancellations, collection, audit and IST reporting |

Start each feature from updated main. Add its PR link here, document assumptions and test steps, address a line-specific review and merge before starting the next branch.
