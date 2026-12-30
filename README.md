# Task Management API

A Java 21 / Spring Boot REST API for managing a task workflow. It includes database persistence, input validation, status transition rules, filtering, pagination, optimistic locking, and automated tests.

## Stack

- Java 21 and Spring Boot 4.2.1
- Spring MVC, Bean Validation, Spring Data JPA
- PostgreSQL for the `postgres` profile; file-backed H2 for an easy local start
- Flyway SQL migrations
- JUnit, Mockito, and MockMvc
- Maven Wrapper and GitHub Actions

## Assignment coverage

| Requirement | Implementation | Verification |
| --- | --- | --- |
| Create with a required title | POST `/api/tasks`, Bean Validation | Creation, blank-title, type, and length-boundary tests |
| List tasks | GET `/api/tasks` | Empty list, filters, and pagination tests |
| Update status | PATCH `/api/tasks/{id}/status` | Valid/invalid status, transition, and version tests |
| Delete by ID | DELETE `/api/tasks/{id}` | Deletion and subsequent 404 tests |
| Validation and status codes | Central advice, strict JSON types, Problem Details | 400/404/405/409/415 checks and 201/204 success checks |
| Edge cases and tests | Unit and HTTP/database tests | Database race and file-restart checks included |
| Reproducible defect reporting | [Defect report](docs/defect-report.md) | Baseline inputs, observed results, fixes, and regression names |

## Run locally

Install a JDK 21 or newer and set `JAVA_HOME`. Maven is downloaded by the wrapper on the first run.

Windows PowerShell:

```powershell
.\mvnw.cmd spring-boot:run
```

macOS / Linux:

```bash
chmod +x mvnw
./mvnw spring-boot:run
```

The API is available at `http://localhost:8080/api/tasks`. The default `local` profile uses a file-backed H2 database under `data/`, so tasks survive application restarts. The database and local environment files are ignored by Git.

## Run with PostgreSQL

With Docker Compose installed, set a local database password and start PostgreSQL:

```powershell
$env:DATABASE_PASSWORD = 'choose-a-local-password'
docker compose up -d --wait
$env:SPRING_PROFILES_ACTIVE = 'postgres'
.\mvnw.cmd spring-boot:run
```

On macOS/Linux:

```bash
export DATABASE_PASSWORD='choose-a-local-password'
docker compose up -d --wait
SPRING_PROFILES_ACTIVE=postgres ./mvnw spring-boot:run
```

The defaults are database `tasks`, username `tasks`, and `jdbc:postgresql://localhost:5432/tasks`. Override `DATABASE_URL`, `DATABASE_USER`, and `DATABASE_PASSWORD` to connect to another instance. `DATABASE_URL` must be a JDBC URL. Flyway applies the schema migration at startup, then Hibernate validates the mapping.

## API

| Method | Endpoint | Behavior |
| --- | --- | --- |
| POST | `/api/tasks` | Create a task; return 201 and a Location header |
| GET | `/api/tasks` | List tasks; optionally filter by `status` and title substring `q` |
| GET | `/api/tasks/{id}` | Retrieve one task |
| PATCH | `/api/tasks/{id}/status` | Update status using the last observed `version` |
| DELETE | `/api/tasks/{id}` | Delete a task; return 204 |
| GET | `/openapi.yaml` | Download the OpenAPI 3 specification |

List parameters: `page` starts at 0; `size` defaults to 20 and must be 1-100. Results are ordered by creation time descending, then UUID descending to break ties. Search is case-insensitive; `%` and `_` are literal characters. Offset pagination does not provide a stable snapshot across concurrent inserts.

### Example workflow in PowerShell

```powershell
$task = Invoke-RestMethod -Method Post -Uri 'http://localhost:8080/api/tasks' `
  -ContentType 'application/json' `
  -Body '{"title":"Write API tests","description":"Cover validation and status updates"}'

Invoke-RestMethod -Uri 'http://localhost:8080/api/tasks?status=TODO&page=0&size=10'

$body = @{status='IN_PROGRESS'; version=$task.version} | ConvertTo-Json
$task = Invoke-RestMethod -Method Patch `
  -Uri "http://localhost:8080/api/tasks/$($task.id)/status" `
  -ContentType 'application/json' -Body $body

Invoke-RestMethod -Method Delete -Uri "http://localhost:8080/api/tasks/$($task.id)"
```

Create requests require a nonblank title of at most 200 characters. Descriptions are optional and limited to 2,000 characters. Input lengths are checked before trimming. Duplicate titles are allowed. Every task starts as `TODO`.

JSON types are strict: text fields must be strings, status must be an enum name, and version must be an integer. Numbers/booleans are not converted to text; fractional or quoted versions and numeric enum ordinals are rejected.

Allowed transitions:

```text
TODO <-> IN_PROGRESS <-> DONE
```

Direct `TODO -> DONE` and `DONE -> TODO` requests return 409. Repeating the current status is allowed. PATCH requires the version returned by GET or a previous update. A stale version returns 409 rather than overwriting newer work; fetch the task and decide whether to retry. JPA's `@Version` also detects concurrent changes between the read and database write. Delete does not require a client version.

### Errors

Errors use `application/problem+json` with a status, title, detail, and request instance. Body validation errors include an `errors` object keyed by field name.

| Status | Cause |
| --- | --- |
| 400 | Missing or blank title, excessive length, malformed JSON, unknown fields, invalid UUID/enum, invalid pagination, missing update version |
| 404 | Well-formed task UUID does not exist |
| 409 | Disallowed status transition or optimistic locking conflict |
| 405 / 415 | Unsupported method or media type |

## Tests

```powershell
.\mvnw.cmd verify
```

Or run `./mvnw verify` on macOS/Linux. Local integration tests use isolated in-memory H2 in PostgreSQL compatibility mode; application data is not touched. GitHub Actions is configured to run the same suite against a real PostgreSQL service.

The tests cover:

- Creation, trimming, optional descriptions, and duplicate titles
- Invalid/missing fields, malformed JSON, unknown properties, and length limits
- Read, delete, malformed IDs, and missing tasks
- Status filters, case-insensitive search, literal SQL wildcard searches, and pagination
- Every status transition, stale-version rejection, and persistence of valid updates
- Availability of the OpenAPI specification
- Rejection of coerced JSON types without creating or changing tasks
- Two independent database transactions updating the same task version
- State retention and write access across a file-backed database restart

To run tests against a separate PostgreSQL database, supply `TEST_DATABASE_URL`, `TEST_DATABASE_USER`, and `TEST_DATABASE_PASSWORD`. Use a dedicated disposable database: the integration tests delete tasks between cases.

## Structure and tradeoffs

```text
src/main/java/com/ayush/taskapi/
  task/   controller, request/response records, service, entity, repository
  error/  centralized exception handling
src/main/resources/
  db/migration/  versioned schema
  static/        OpenAPI specification
src/test/        service unit tests and HTTP/database integration tests
```

Controllers handle HTTP and validation; the service owns transaction boundaries and workflow rules; the repository handles persistence. Response records keep the persistence entity out of the public API.

This is a single-user learning/portfolio API. It has no authentication, task ownership, or user isolation. Add those before deploying it for shared use. The OpenAPI file is maintained manually rather than generated. This project does not claim cloud deployment, production traffic, or performance benchmarks.
