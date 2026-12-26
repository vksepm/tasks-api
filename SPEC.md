# Spec: Tasks API — V1

Status: Draft — awaiting approval
Source intent: `docs/intent/tasks-api.md` (confirmed 2026-12-25)
Date: 2026-12-25

> Framework behavior referenced below was checked against the official documentation for the
> versions in `pom.xml` (Spring Boot 4.0.11 → Spring Framework 7.0.12, Testcontainers 2.0.5,
> Flyway 11.14.1).
> See [References](#references). URLs under `/spring-boot/4.0/` are the canonical location for
> the 4.0.0 release line (`docs.spring.io/spring-boot/4.0.0/...` redirects there).

---

## 1. Objective

Build a small CRUD HTTP API for tasks on the existing Spring Boot 4.0.11 + PostgreSQL skeleton.

- **User:** the owner, using their own scripts and REST clients (curl, Postman, etc.). No
  third-party consumers.
- **Scope:** one global task list, no authentication, no users or ownership. Any caller can
  create, read, update, and delete any task.
- **Core behavior:** a task has an `id`, a `title`, and an optional `completedAt` timestamp
  (`null` = open). Completing a task sets `completedAt`; reopening sets it back to `null`.
  Completed tasks stay in the list and are counted in pagination totals. Deleting is a hard
  delete.
- **Success looks like:** every endpoint and status code in this spec behaves as written,
  every error uses the single RFC 9457 Problem Details envelope, pagination and idempotency
  rules hold, and the test suite proves it against real PostgreSQL.

### Confirmed decisions and assumptions (2026-12-25)

All open questions from the draft were answered on 2026-12-25; the decisions below are applied
throughout this spec.

1. **`CONSTRAINTS.md` exists** at the repository root with the project's default quality gates
   (see `CONSTRAINTS.md`).
2. **RFC 9457 replaces RFC 7807.** RFC 9457 ("Problem Details for HTTP APIs") obsoletes RFC
   7807; the basic members and `application/problem+json` media type are unchanged. Spring's
   `ProblemDetail` implements RFC 9457, and the intent document names RFC 9457. This spec uses
   RFC 9457 and treats "RFC 7807 ProblemDetail" in the request as meaning this same envelope.
3. **Primary key is a UUID** (version 4, random, server-generated), exposed as a canonical
   lowercase hyphenated JSON string.
4. **Completion uses a boolean command.** `PATCH` accepts `{"completed": true|false}`; the
   server stamps `completedAt` with the current time on the open → completed transition and
   never overwrites it on repeated `true`. `PATCH` also accepts an optional `title`, so title
   remains editable.
5. **V1 API fields are exactly `id`, `title`, `completedAt`.** An internal `created_at` column
   (never exposed in the API) supplies deterministic creation-order pagination now that ids
   are random UUIDs.
6. **Title normalization:** leading/trailing whitespace is trimmed before blank/length
   validation and storage; max 255 characters; non-blank. Responses return the trimmed title.
7. **Schema management:** Flyway migration `V1__create_tasks.sql` with Hibernate
   `spring.jpa.hibernate.ddl-auto=validate`.
8. **PostgreSQL 17** is the target database version, including for the test container image.
9. **Build JDK is 25 targeting Java 21.** The full OpenJDK 25.0.5.1 JDK is installed; no
   `pom.xml` Java-version change is needed.

---

## 2. Tech Stack

| Component | Version / choice | Notes |
|---|---|---|
| Build/runtime JDK | OpenJDK 25 (installed: 25.0.5.1) | Must be a **full JDK** (`javac` + `lib/ct.sym`), not JRE-only; Boot 4.0 supports Java 17–27 |
| Java language/bytecode target | 21 | `pom.xml` `<java.version>21</java.version>`; Boot parent sets `maven.compiler.release=21`. Code must compile with `--release 21` — no Java 22+ syntax/APIs or preview features. |
| Spring Boot | 4.0.11 (parent) | Existing `pom.xml`; docs for the 4.0 line cited below |
| Spring Framework | 7.0.12 | Managed by Boot 4.0.11 BOM |
| Spring Web MVC | `spring-boot-starter-webmvc` | Existing dependency |
| Spring Data JPA / Hibernate | `spring-boot-starter-data-jpa` | Existing dependency |
| Bean Validation | `spring-boot-starter-validation` | Existing dependency |
| PostgreSQL driver | Managed by Boot BOM | Existing runtime dependency |
| Flyway | 11.14.1 (BOM) | Decided: `spring-boot-starter-flyway` + `org.flywaydb:flyway-database-postgresql`; migrations in `classpath:db/migration` |
| Actuator | `spring-boot-starter-actuator` | Existing dependency |
| Jackson | 3.1.10 (Jackson 2: 2.21.10) | Boot BOM overridden for patched CVE fixes; camelCase JSON, ISO-8601 instants |
| JUnit 5 / Mockito / AssertJ | Managed by Boot test starters | Existing test starters in `pom.xml` |
| Testcontainers | 2.0.5 (BOM) | **Must be added** (see below) |
| Spotless | 3.12.0 (Maven plugin) | Formatting gate (`spotless:check`); Eclipse JDT formatter with the project's tab style |
| SpotBugs | 4.10.5.0 (Maven plugin) | Static analysis gate (`spotbugs:check`); `threshold=Default` (Medium and High priority), `effort=Max` |
| JaCoCo | 0.8.16 (Maven plugin) | Coverage report written during `test`; changed-line ≥ 80% gate via `scripts/check-changed-coverage.py` |
| OWASP dependency-check | 13.1.0 (Maven plugin) | Dependency vulnerability gate (`org.owasp:dependency-check-maven:check`); fails at CVSS ≥ 7.0 |
| ArchUnit | 1.5.1 (`archunit-junit5`, test) | Package-cycle rule run by `./mvnw test` (`ArchitectureTest`) |

**Build environment note (updated 2026-12-25):** The machine has the full OpenJDK 25.0.5.1
JDK installed (`openjdk-25-jdk`, `javac 25.0.5.1`); `./mvnw -o -q test-compile` succeeds.
Boot 4.0 supports Java 17 through 27, Maven Wrapper 3.10.2 runs on JDK 25, and JDK 25 compiles
and runs this project targeting Java 21 — so `pom.xml` does not need a Java-version change.
Every environment (including CI) must use a **full JDK**, not a JRE-only package: a JRE-only
install lacks `lib/ct.sym` and fails with `error: release version 21 not supported`. Do not
bump `<java.version>` to 25; it is unnecessary and is an Ask-first change.

**Dependencies to add (approved by the 2026-12-25 decisions; Testcontainers and Flyway
entries not yet in `pom.xml`):**

- `org.springframework.boot:spring-boot-testcontainers` (test) — provides `@ServiceConnection`.
- `org.testcontainers:testcontainers-postgresql` (test) — PostgreSQL container module.
- `org.testcontainers:testcontainers-junit-jupiter` (test) — `@Testcontainers` / `@Container`.
- `org.springframework.boot:spring-boot-starter-flyway` — Flyway auto-configuration and core.
- `org.flywaydb:flyway-database-postgresql` (runtime) — PostgreSQL support for Flyway.

Quality tooling is wired in `pom.xml` (approved 2026-12-25): `spotless-maven-plugin`
3.12.0, `spotbugs-maven-plugin` 4.10.5.0, `jacoco-maven-plugin` 0.8.16,
`dependency-check-maven` 13.1.0, and `com.tngtech.archunit:archunit-junit5` 1.5.1 (test,
package-cycle architecture rule). Versions for Testcontainers and Flyway remain managed by
the Boot 4.0.11 BOM. Any other dependency change is Ask first.

No Lombok, no MapStruct, no Spring Security, no H2, no SpringDoc in V1.

**Spring Boot 4 packaging notes verified in the docs:**

- `@WebMvcTest` is in `org.springframework.boot.webmvc.test.autoconfigure`.
- `@DataJpaTest` is in `org.springframework.boot.data.jpa.test.autoconfigure`.
- `@AutoConfigureTestDatabase` is in `org.springframework.boot.jdbc.test.autoconfigure`.
- `@ServiceConnection` is in `org.springframework.boot.testcontainers.service.connection`.
- `@MockitoBean` comes from Spring Framework
  (`org.springframework.test.context.bean.override.mockito.MockitoBean`); do not use the
  removed `@MockBean`.

---

## 3. Commands

Run from the repository root. The Maven wrapper (`./mvnw`) is committed.

Prerequisites: a **full JDK** (installed: full OpenJDK 25; see the build environment note in
§2) and Docker for the Testcontainers persistence tests. A reachable PostgreSQL 17 is needed
only to run the application locally, not for tests.

```bash
# Run the full test suite (requires Docker for Testcontainers persistence tests)
./mvnw test

# Run one test class
./mvnw test -Dtest=TaskControllerTest

# Run one test method
./mvnw test -Dtest=TaskControllerTest#createTask_returns201WithLocation

# Clean build + tests (runs JaCoCo report and ArchUnit ArchitectureTest)
./mvnw clean verify

# Formatting check (Spotless, Eclipse JDT, project tab style)
./mvnw spotless:check

# Static analysis (SpotBugs; Medium and High priority findings fail; compile first
# because spotbugs:check alone skips analysis when target/classes is empty)
./mvnw compile spotbugs:check

# Changed-line coverage gate (reads the JaCoCo report from ./mvnw test; no second test run)
python3 scripts/check-changed-coverage.py --base main

# Dependency vulnerability scan (OWASP dependency-check; fails at CVSS >= 7.0).
# Set NVD_API_KEY in the environment for online NVD updates (CI); the first sync
# without a key can be rate-limited (HTTP 429).
# Setting SONATYPE_OSS_INDEX_TOKEN also enables the Sonatype OSS Index analyzer
# (Sonatype Guide PAT; username is not required).
./mvnw org.owasp:dependency-check-maven:check

# Run the application locally (requires a reachable PostgreSQL 17 instance)
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/tasks \
SPRING_DATASOURCE_USERNAME=tasks \
SPRING_DATASOURCE_PASSWORD=tasks \
./mvnw spring-boot:run
```

- Formatting is enforced by Spotless (`./mvnw spotless:check`); apply with
  `./mvnw spotless:apply`. Existing source layout and tabs (per §7) are the baseline.
- `./mvnw test` is the verification gate for every task and before every commit; it also runs
  ArchUnit's `ArchitectureTest` and writes `target/site/jacoco/jacoco.xml`. Tests must not be
  skipped or disabled to make the build pass.
- `./mvnw verify` does not run the explicit Spotless, SpotBugs, changed-coverage, or
  dependency-check gates; run those commands directly (or in CI) per `CONSTRAINTS.md`.

---

## 4. Data Model

Single table, `tasks`. V1 schema, applied by the Flyway migration
`src/main/resources/db/migration/V1__create_tasks.sql`:

```sql
CREATE TABLE tasks (
    id           UUID PRIMARY KEY,
    title        VARCHAR(255) NOT NULL CHECK (title = btrim(title) AND btrim(title) <> ''),
    completed_at TIMESTAMPTZ  NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
```

| Column | Type | Null? | Rules |
|---|---|---|---|
| `id` | `UUID` | No | Primary key; server-generated UUIDv4 (`UUID.randomUUID()`); exposed as a canonical lowercase hyphenated JSON string. Never reused. |
| `title` | `VARCHAR(255)` | No | Required; JSON string; leading/trailing whitespace is trimmed (Java `String.strip()`) before validation and storage; the trimmed value must be non-empty and at most 255 characters; stored trimmed. Duplicates allowed. |
| `completed_at` | `TIMESTAMPTZ` | Yes | `NULL` = open. Non-null = UTC instant stamped by the server only when transitioning open → completed (`PATCH {"completed": true}`), and cleared on reopen (`false`). Never client-supplied. |
| `created_at` | `TIMESTAMPTZ` | No | **Internal, never exposed in the API.** Set by the server from the injected `Clock` on insert; provides deterministic creation-order pagination: `ORDER BY created_at ASC, id ASC`. |

Rules:

- The API task representation has exactly `id`, `title`, and `completedAt`; `created_at`
  exists only to order list queries now that ids are random UUIDs.
- No other columns exist in V1. No `updated_at`, `version`, or soft-delete flag.
- No unique constraints; no secondary indexes are required at V1 scale. The primary-key index
  serves point lookups; list queries order by `created_at, id`.
- Completed tasks are never removed or hidden by completion. Only `DELETE` removes a row.
- JPA entity `Task` maps `UUID id` (assigned before persist, no `@GeneratedValue`),
  `Instant completedAt`, and `Instant createdAt`. The entity is internal; API responses use
  separate DTO records and never serialize `createdAt`.
- **Schema management is decided:** Flyway runs `V1__create_tasks.sql` on startup (default
  location `classpath:db/migration`); Hibernate runs with
  `spring.jpa.hibernate.ddl-auto=validate`. `ddl-auto=update`, `create-drop`, and schema
  generation are never used, including in tests. Any schema change is a new Flyway migration
  and requires approval (Ask first).

---

## 5. API Contract

### 5.1 Conventions

- Base path: `/tasks` (no `/api`, no `/v1` prefix — versioning is out of scope).
- Requests and successful responses use `application/json`.
- All error responses use `application/problem+json` (§5.5).
- JSON property names are camelCase: `id`, `title`, `completedAt`, `items`, `page`, `size`,
  `total`, `type`, `status`, `detail`, `instance`, `errors`.
- Timestamps are server-assigned. Responses render `completedAt` as an ISO-8601 UTC instant
  with a `Z` suffix, e.g. `2026-12-25T10:15:30Z`. Clients never send timestamps; the internal
  `createdAt` ordering column is never serialized.
- IDs are canonical lowercase hyphenated UUID strings (version 4, e.g.
  `3fa85f64-5717-4562-b3fc-2c963f66afa6`) serialized as JSON strings. A path `{id}` that is
  not a valid UUID is a `400`.
- Only the endpoints and methods below are supported. Any other method on `/tasks` or
  `/tasks/{id}` returns `405` with an `Allow` header. Any unmatched path (e.g. `/healthz`,
  `/tasks/3fa85f64-5717-4562-b3fc-2c963f66afa6/sub`) returns `404` with the problem envelope.

### 5.2 Task representation

```json
{
  "id": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "title": "Buy milk",
  "completedAt": null
}
```

Completed task:

```json
{
  "id": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "title": "Buy milk",
  "completedAt": "2026-12-25T10:15:30Z"
}
```

All three fields are always present. `completedAt` is `null` when open.

### 5.3 Endpoints

#### `POST /tasks` — create a task

Request (`Content-Type: application/json`; any other or missing content type → `415`):

```json
{ "title": "Buy milk" }
```

Rules:

- `title` is required and must be a JSON string. Leading and trailing whitespace is trimmed
  before validation and storage; the trimmed value must be non-empty and at most 255
  characters. Responses return the trimmed title.
- Only `title` is accepted. Unknown fields (including `id`, `completed`, and `completedAt`) →
  `400`. Tasks are always created open (`completedAt: null`).
- On success: `201 Created`, `Location: /tasks/{id}` (relative path with the UUID), body is
  the created task.

#### `GET /tasks` — list tasks

Query parameters: `page` and `size` (§5.6). Response `200 OK`:

```json
{
  "items": [
    {
      "id": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
      "title": "Buy milk",
      "completedAt": null
    },
    {
      "id": "9b2c4d6e-1f3a-4b5c-8d7e-6f0a1b2c3d4e",
      "title": "Pay rent",
      "completedAt": "2026-12-25T09:00:00Z"
    }
  ],
  "page": 0,
  "size": 20,
  "total": 42
}
```

Rules:

- Returns all tasks, open and completed, ordered by creation order: `created_at ASC, id ASC`
  (the internal `created_at` is not exposed).
- Empty database → `200` with `items: []`, `total: 0`, and the requested/default `page`/`size`.
- Invalid `page` or `size` → `400` (§5.6).
- Parameters other than `page` and `size` are ignored in V1 (sorting/filtering is out of scope).

#### `GET /tasks/{id}` — get one task

- `200 OK` with the task representation.
- `404` if no task has that UUID.
- `400` if `{id}` is not a valid UUID (`errors` entry with field `id`).

#### `PATCH /tasks/{id}` — partially update a task

Request (`Content-Type: application/json`; any other or missing content type → `415`).

Complete the task:

```json
{ "completed": true }
```

Reopen the task:

```json
{ "completed": false }
```

Update title and completion together:

```json
{ "title": "Buy oat milk", "completed": true }
```

Rules:

- Body must be a JSON object containing at least one of `title` or `completed`; `{}` → `400`
  (`errors` entry with field `$`).
- Unknown fields → `400`. In particular, `completedAt` is not accepted on `PATCH`; clients
  send `completed` only.
- `title`, when present: must be a JSON string. Leading and trailing whitespace is trimmed;
  the trimmed value must be non-empty and at most 255 characters; stored trimmed. Explicit
  `"title": null` → `400`. Omitted `title` → unchanged. Title can be edited on open or
  completed tasks; a title change never alters `completedAt`, `created_at` (list position),
  or completion state, and a title equal to the stored title is an accepted no-op.
- `completed`, when present: must be a JSON boolean, `true` or `false`. Strings (`"true"`),
  numbers (`1`), and `null` → `400` with field `completed`. Omitted `completed` → unchanged.
  - `true`: when the task is open (`completedAt` is `null`), the server stamps `completedAt`
    with the current UTC time; when the task is already completed, `completedAt` is left
    unchanged. The timestamp is never moved by a repeated `true`.
  - `false`: sets `completedAt` to `null` (reopen). When already open, it is a no-op.
- `400` if `{id}` is not a valid UUID (`errors` entry with field `id`).
- Unknown fields, type errors, or validation errors reject the whole request: no partial
  update is applied.
- On success: `200 OK` with the full updated task. `404` if the task does not exist.

#### `DELETE /tasks/{id}` — hard-delete a task

- On success: `204 No Content` with an empty body.
- `404` if the task does not exist (including when it was already deleted).
- `400` if `{id}` is not a valid UUID.
- Row is permanently removed; no soft delete or undo.

### 5.4 Status code matrix

| Endpoint | 2xx | 400 | 404 | 405 | 415 | 500 |
|---|---|---|---|---|---|---|
| `POST /tasks` | 201 | validation, type, unknown field, malformed JSON | — | unsupported method | non-JSON / missing `Content-Type` | unexpected error |
| `GET /tasks` | 200 | invalid `page`/`size` | — | unsupported method | — | unexpected error |
| `GET /tasks/{id}` | 200 | malformed `id` | task missing | unsupported method | — | unexpected error |
| `PATCH /tasks/{id}` | 200 | malformed `id`, invalid body (`{}`, bad `title`/`completed`), unknown field | task missing | unsupported method | non-JSON / missing `Content-Type` | unexpected error |
| `DELETE /tasks/{id}` | 204 | malformed `id` | task missing | unsupported method | — | unexpected error |
| Unmatched path | — | — | 404 | — | — | — |

Notes:

- `405` responses include an `Allow` header listing the supported methods for that path.
- When a request is both malformed/invalid and targets a missing task, request validation
  happens before lookup: `PATCH /tasks/00000000-0000-4000-8000-000000000000` with an invalid
  body returns `400`, not `404`.
- No other status codes are part of the V1 contract.

### 5.5 Error envelope (Problem Details)

Exactly one error format is used for every error response: an RFC 9457 `ProblemDetail` body
produced by a single `@RestControllerAdvice` (extending `ResponseEntityExceptionHandler`),
served as `Content-Type: application/problem+json`.

| Member | Type | Rule |
|---|---|---|
| `type` | string (URI reference) | Stable problem type URN from the table below. |
| `title` | string | Short, human-readable summary; fixed per status from the table below. |
| `status` | number | HTTP status code, matching the response status. |
| `detail` | string | Human-readable explanation of this occurrence. Never contains exception class names, exception messages, stack traces, SQL, or database internals. |
| `instance` | string (URI reference) | Request path without query string, e.g. `/tasks/3fa85f64-5717-4562-b3fc-2c963f66afa6`. Set explicitly by the handler. |
| `errors` | array of objects | **Only on `400`**; omit on all other statuses. Each entry is `{ "field": string, "message": string }`. |

Problem types by status:

| Status | `type` | `title` |
|---|---|---|
| 400 | `urn:tasks-api:problem:bad-request` | `Bad Request` |
| 404 | `urn:tasks-api:problem:not-found` | `Not Found` |
| 405 | `urn:tasks-api:problem:method-not-allowed` | `Method Not Allowed` |
| 415 | `urn:tasks-api:problem:unsupported-media-type` | `Unsupported Media Type` |
| 500 | `urn:tasks-api:problem:internal-error` | `Internal Server Error` |

`errors` rules:

- Present only with `400`, when the request can be tied to one or more inputs.
- `field` is the JSON property name for body fields (`title`, `completed`), the query
  parameter name (`page`, `size`), the path variable name (`id`), the name of an unknown JSON
  property (e.g. `completedAt`), or `$` for whole-body problems (unparseable JSON, empty
  `PATCH` object).
- All detected field errors are returned, not just the first.
- `message` is human-readable and intended for developers; exact wording is not a stability
  contract (clients should key off `status`, `type`, and `field`).
- Actionable detail, e.g. the allowed range for `size`, is placed in `detail` or the field
  message.

Example — validation failure (`POST /tasks` with `{"title": "   "}`):

```http
HTTP/1.1 400 Bad Request
Content-Type: application/problem+json
```

```json
{
  "type": "urn:tasks-api:problem:bad-request",
  "title": "Bad Request",
  "status": 400,
  "detail": "Request validation failed.",
  "instance": "/tasks",
  "errors": [
    { "field": "title", "message": "must not be blank" }
  ]
}
```

Example — missing task (`GET /tasks/00000000-0000-4000-8000-000000000000`):

```json
{
  "type": "urn:tasks-api:problem:not-found",
  "title": "Not Found",
  "status": 404,
  "detail": "Task 00000000-0000-4000-8000-000000000000 was not found.",
  "instance": "/tasks/00000000-0000-4000-8000-000000000000"
}
```

Example — unsupported method (`PUT /tasks/3fa85f64-5717-4562-b3fc-2c963f66afa6`):

```http
HTTP/1.1 405 Method Not Allowed
Allow: GET, PATCH, DELETE
Content-Type: application/problem+json
```

```json
{
  "type": "urn:tasks-api:problem:method-not-allowed",
  "title": "Method Not Allowed",
  "status": 405,
  "detail": "Method PUT is not supported for this resource.",
  "instance": "/tasks/3fa85f64-5717-4562-b3fc-2c963f66afa6"
}
```

Example — unsupported media type (`POST /tasks` with `Content-Type: text/plain`):

```json
{
  "type": "urn:tasks-api:problem:unsupported-media-type",
  "title": "Unsupported Media Type",
  "status": 415,
  "detail": "Content type is not supported. Use application/json.",
  "instance": "/tasks"
}
```

Example — unexpected server error:

```json
{
  "type": "urn:tasks-api:problem:internal-error",
  "title": "Internal Server Error",
  "status": 500,
  "detail": "An unexpected error occurred.",
  "instance": "/tasks"
}
```

Error-handling requirements:

- A single advice class handles: custom validation exceptions, `MethodArgumentNotValidException`,
  `HttpMessageNotReadableException`, `MethodArgumentTypeMismatchException`,
  `MissingServletRequestParameterException`, `NoResourceFoundException`,
  `HttpRequestMethodNotSupportedException`, `HttpMediaTypeNotSupportedException`, all other
  `ErrorResponse`/Spring MVC exceptions via the base class, and a catch-all `Exception` → 500.
- All 400 details are safe to expose. The catch-all 500 handler logs the exception server-side
  and always returns the fixed generic detail shown above. It never echoes exception messages
  or stack traces.
- The existing Boot default error response (`BasicErrorController` shape) must never be
  returned by the API; the advice produces ProblemDetail for every error path, including
  unmatched routes.
- Spring Framework 7.0's `ProblemDetail` defaults `instance` to the current URL path when unset;
  the advice sets it explicitly so the behavior is independent of framework defaults (see
  References).

### 5.6 Pagination

`GET /tasks` uses offset pagination.

| Parameter | Default | Allowed values | On violation |
|---|---|---|---|
| `page` | `0` | integer ≥ 0 | `400`, `errors` entry for `page` |
| `size` | `20` | integer 1–100 | `400`, `errors` entry for `size` |

Rules:

- Omitted (or empty) parameter → default. Non-integer, negative `page`, or `size` outside
  1–100 → `400`. Values are never clamped or rounded.
- Ordering is always creation order: `created_at ASC, id ASC` (internal `created_at`, not
  exposed; `id` breaks ties). There is no `sort` or filter parameter.
- `total` is the count of all tasks in the database, independent of `page`/`size`.
- `page` and `size` in the response echo the effective request values.
- A `page` beyond the last page returns `200` with `items: []` and the real `total`; it is not
  an error.
- No HATEOAS links, no `totalPages`, no cursor/keyset tokens.
- Pagination is not a snapshot: concurrent inserts/deletes may shift items between pages.
  Clients must not rely on cross-page stability without de-duplicating by `id`.

Errors example (`GET /tasks?page=-1&size=101`): `400` with `errors` entries for `page` and
`size`.

### 5.7 Idempotency and concurrency

| Operation | Safe | Idempotent | Behavior on repeat |
|---|---|---|---|
| `GET /tasks`, `GET /tasks/{id}` | Yes | Yes | Same response unless data changed. |
| `POST /tasks` | No | **No** | Each valid call creates a new task with a new id. |
| `PATCH /tasks/{id}` | No | Yes | Same request applied again yields `200` with the identical representation: repeated `completed: true` keeps the original `completedAt`, repeated `completed: false` keeps it `null`. |
| `DELETE /tasks/{id}` | No | Yes (state) | First call `204`; repeats return `404`; the task stays absent. |

Rules:

- **No `Idempotency-Key` support in V1.** Clients must not automatically retry `POST /tasks`
  after an ambiguous failure (timeout, dropped connection); doing so may create duplicates.
  Retrying `PATCH` and `DELETE` is safe as described above.
- **`PATCH` is idempotent for a stable state.** The server stamps `completedAt` with the
  current time only on the open → completed transition:
  - Repeating `{"completed": true}` on an already completed task returns `200` with the
    original `completedAt` unchanged; it never moves the timestamp.
  - Repeating `{"completed": false}` leaves the task open (`completedAt: null`).
  - Repeating the same trimmed `title` changes nothing.
  - Completion is reversible and has no side effects: it does not delete, archive, reorder,
    or alter `title`, and the task remains in `GET /tasks` and `total`. Reopening (`false`)
    and completing again (`true`) is a new transition and stamps a fresh completion time.
- **Clients never supply timestamps.** `completedAt` is rejected on `POST` and `PATCH`; the
  server's clock is authoritative for `completedAt` and the internal `created_at`.
- **`DELETE` idempotency is about final state.** The second call returns `404`, not `204`; a
  client that gets `404` after an ambiguous delete can treat the task as gone.
- **`PATCH` after deletion** returns `404`; the resource no longer exists.
- **Failed writes are atomic.** Any `400`, `404`, or `415` leaves the task and task list
  unchanged.
- **Concurrency:** last write wins. There is no `ETag`, `If-Match`, or optimistic locking in
  V1; concurrent `PATCH`/`DELETE` requests may overwrite each other. This is documented and
  accepted for single-owner use; sequential repeats are idempotent as above, concurrent
  transitions are not serialized.
- **Read-after-write:** a successful write is committed before the response is sent; a
  subsequent `GET` on the same instance reflects it. No caching layer exists.

---

## 6. Project Structure

```
SPEC.md                                  This specification
docs/intent/tasks-api.md                 Confirmed intent (source for this spec)
pom.xml                                  Maven build (Boot 4.0.11 parent) + quality plugins
scripts/check-changed-coverage.py        Changed-line coverage gate (JaCoCo XML + git diff)

src/main/java/com/example/tasks/
  TasksApiApplication.java               Spring Boot entry point (existing)
  task/
    Task.java                            JPA entity mapped to tasks
    TaskRepository.java                  Spring Data JPA repository
    TaskService.java                     Transactional business logic; throws domain exceptions
    TaskController.java                  REST endpoints and request/response DTO records
  error/
    TaskNotFoundException.java           Domain exception mapped to 404
    GlobalExceptionHandler.java          @RestControllerAdvice -> ProblemDetail for every error
  config/
    ClockConfig.java                     Exposes Clock.systemUTC() bean for server timestamps

src/main/resources/
  application.properties                 Datasource/JPA config (ddl-auto=validate; no secrets)
  db/migration/V1__create_tasks.sql      Flyway migration for the tasks table

src/test/java/com/example/tasks/
  TasksApiApplicationTests.java          Context load test, backed by Testcontainers Postgres
  ArchitectureTest.java                  ArchUnit rule: zero cycles in the package graph
  task/
    TaskControllerTest.java              @WebMvcTest + @MockitoBean TaskService
    TaskRepositoryTest.java              @DataJpaTest + Testcontainers real Postgres
    TaskServiceTest.java                 Plain JUnit 5 + Mockito
  support/
    PostgresTestSupport.java             Shared static PostgreSQL container / annotations (optional)
```

Rules:

- Package-by-feature (`task`, `error`); keep it flat. Do not add layers or abstractions that
  are not needed by the endpoints above.
- DTOs are Java `record`s in `TaskController` (or a small `task/dto` package if they grow).
- Dependencies flow one way: controller → service → repository → entity. The controller
  never returns `Task` entities and the repository never sees HTTP types.
- No `CommandLineRunner` seed data in production code.

---

## 7. Code Style

Follow the existing skeleton style: Java 21 language level (compiled by the installed JDK 25
with `--release 21`), package `com.example.tasks`, constructor
injection (no field injection), no Lombok, small focused classes. Prefer records for DTOs and
immutable value objects. Use `UUID` for ids and ISO-8601 UTC `Instant` for `completedAt` and
`createdAt`.

Illustrative shape (not final code):

```java
record TaskResponse(UUID id, String title, Instant completedAt) {}

record CreateTaskRequest(@NotBlank @Size(max = 255) String title) {
    CreateTaskRequest {
        title = (title == null) ? null : title.strip();
    }
}

@RestController
@RequestMapping("/tasks")
class TaskController {

    private final TaskService tasks;

    TaskController(TaskService tasks) {
        this.tasks = tasks;
    }

    @PostMapping
    ResponseEntity<TaskResponse> create(@Valid @RequestBody CreateTaskRequest request) {
        TaskResponse created = tasks.create(request.title());
        return ResponseEntity.created(URI.create("/tasks/" + created.id())).body(created);
    }
}
```

Conventions:

- Keep validation at the HTTP boundary (Bean Validation on DTOs, explicit checks for query
  params, UUID path variables, and PATCH field presence); internal service code trusts its
  inputs and enforces domain existence rules (`404`).
- Normalize `title` with `String.strip()` once at the request boundary; validate and store the
  trimmed value. Do not trim again in the service or repository and do not normalize ids.
- Server timestamps come from an injected `java.time.Clock` (`Clock.systemUTC()` in
  `ClockConfig`; a fixed clock in tests). Never call `Instant.now()` directly.
- `PATCH` uses a presence-aware request DTO for `title` and `completed`. `completed` is a
  boolean command: `true` stamps `completedAt` only when it is currently `null`; `false` sets
  it to `null`.
- Generate ids with `UUID.randomUUID()` in the service before saving; never derive ids from
  input or accept client-supplied ids.
- Throw a dedicated `TaskNotFoundException` from the service instead of returning `null` or
  `Optional` to the controller.
- All transaction boundaries live on `TaskService` methods; keep controllers free of
  persistence calls.
- Formatting matches the existing files (tabs for indentation, standard Java layout).
- Error messages and ProblemDetail construction are centralized in `GlobalExceptionHandler`;
  controllers never build error bodies.

---

## 8. Testing Strategy

**Frameworks:** JUnit 5 (Jupiter), AssertJ assertions, Mockito, Spring Boot test slices,
Testcontainers with real PostgreSQL. All tests live under `src/test/java` mirroring main
packages.

### Test levels

| Level | Slice / tooling | What it must prove |
|---|---|---|
| Controller (`TaskControllerTest`) | `@WebMvcTest(TaskController.class)` with `@MockitoBean TaskService`, MockMvc (MockMvcTester preferred) | Routing, request parsing, UUID path parsing, title trimming/validation, `completed` boolean validation, status codes, `Location`/`Allow` headers, JSON response shapes, pagination params/defaults, every error branch of the ProblemDetail envelope (`400`/`404`/`405`/`415`/`500`), `application/problem+json` content type, no internals leaked on `500`, unmatched routes → `404` envelope. |
| Persistence (`TaskRepositoryTest`) | `@DataJpaTest` + `@AutoConfigureTestDatabase(replace = NONE)` + `@Testcontainers` + static `@Container @ServiceConnection PostgreSQLContainer` | Real PostgreSQL behavior with the Flyway migration applied: UUID primary key round-trip (application-generated, no sequence), internal `created_at` persistence and `ORDER BY created_at, id` paging, round-trip of `null` and non-null `completed_at` in UTC, count query, delete, title check constraint (trimmed, non-empty, max length). Tests are transactional and roll back by default. |
| Service (`TaskServiceTest`) | Plain JUnit 5 + Mockito (`@ExtendWith(MockitoExtension.class)`), no Spring context, with a fixed/stubbed `Clock` | Business rules: create assigns UUID, `createdAt`, and null `completedAt`; title trimming and whitespace-only rejection; get; patch (`completed: true` stamps now only on an open task; repeated `true` preserves the timestamp; `false` clears; `false` on open is a no-op; title-only; both fields); delete; not-found exceptions; atomicity (no save on invalid input); pagination delegation. |
| Context (`TasksApiApplicationTests`) | Existing `@SpringBootTest` context load | Application context starts against Testcontainers PostgreSQL with the Flyway migration applied, not a local database. |
| Architecture (`ArchitectureTest`) | ArchUnit JUnit 5 (`@AnalyzeClasses`, `@ArchTest`) with tests excluded | Zero cycles in the package dependency graph under `com.example.tasks`; runs with every `./mvnw test`. |

Testcontainers and schema requirements:

- Use a pinned image (`postgres:17-alpine`) via a shared static container so the suite starts
  Docker once; `@ServiceConnection` supplies the datasource (`PostgresTestSupport` can hold the
  shared annotations/container).
- Persistence tests must **never** use H2 or any in-memory database. Docker is a hard
  prerequisite for the test suite; do not disable tests when Docker is missing.
- Flyway migration `V1__create_tasks.sql` is the only source of schema in tests;
  `spring.jpa.hibernate.ddl-auto=validate` applies; never use Hibernate schema generation.
- No test may depend on execution order or on data left by another test.

### Required coverage (behavioral, not a percentage)

Every row of the status-code matrix and every rule in §5.5–§5.7 must have at least one
automated test, including at minimum:

- `POST /tasks`: `201` + `Location: /tasks/{uuid}` + open task; surrounding whitespace in
  `title` is trimmed in the stored and returned task; whitespace-only, missing, non-string, or
  >255-character (after trimming) `title` → `400` with field error; title of exactly 255
  trimmed characters accepted; unknown fields (including `completed` and `completedAt`) →
  `400`; malformed JSON → `400`; wrong `Content-Type` → `415`; duplicate titles allowed (two
  creates both succeed).
- `GET /tasks`: defaults `page=0,size=20`; explicit `page`/`size`; `page` past end → `200`
  with `items: []` and real `total`; `size=100` accepted; `size=101` / `0` / non-numeric and
  `page=-1` / non-numeric → `400` with field errors; order is creation order
  (`created_at ASC, id ASC`, verified with multiple creates); completed tasks included in
  `items` and `total`.
- `GET /tasks/{id}`: `200`; missing UUID → `404`; malformed id (not a UUID, e.g. `not-a-uuid`
  or `1`) → `400`; unknown path → `404`.
- `PATCH /tasks/{id}`: `{"completed": true}` on an open task sets `completedAt` from the
  clock; repeating `{"completed": true}` (with the clock advanced) returns the same
  `completedAt`; `{"completed": false}` clears it to `null` and repeating it stays `null`;
  complete → reopen → complete stamps a fresh timestamp; title-only update trims; both fields
  together; `completed` as string/number/`null` → `400`; `completedAt` field → `400` unknown
  field; `"title": null`, whitespace-only title, and too-long title → `400`; `{}` → `400`;
  malformed id → `400`; missing UUID → `404`; failed patch leaves task unchanged; wrong
  `Content-Type` → `415`.
- `DELETE /tasks/{id}`: `204` empty body; task gone afterwards; repeat → `404`; malformed id
  → `400`; missing UUID → `404`.
- Errors: every status in §5.5 uses the correct `type`, `title`, `status`, `detail`,
  `instance`; `errors` appears only on `400`; `405` has `Allow`; `500` hides exception text;
  `Content-Type` is `application/problem+json`.
- Numeric coverage gates are governed by `CONSTRAINTS.md`: changed lines must have ≥ 80%
  coverage, measured from the JaCoCo report produced by `./mvnw test` via
  `scripts/check-changed-coverage.py` (no second test run). The behavioral coverage above is
  mandatory regardless of numeric thresholds.

`@WebMvcTest` slice behavior is documented in the Spring Boot testing reference; test-slice
package names differ from Boot 3.x because Boot 4 split test auto-configuration into modules
(see References).

---

## 9. Boundaries

### Always

- Read and follow `CONSTRAINTS.md` before writing code and never weaken it
  to make a change pass.
- Verify Spring Boot 4.0 / Spring Framework 7.0 behavior against `docs.spring.io` before
  implementing a framework pattern; cite the URL in code comments or the PR description.
- Run `./mvnw test` before declaring work done; keep all tests passing with no skips.
- Validate all external input at the HTTP boundary; use DTOs, never expose JPA entities.
- Use the single ProblemDetail envelope for every error; never leak internals on `500`.
- Source all timestamps from the injected `Clock`; serialize `completedAt` as UTC ISO-8601
  with `Z`; never serialize the internal `createdAt`.
- Keep the spec in sync: change `SPEC.md` first when behavior changes.
- Use Testcontainers real PostgreSQL and Flyway migrations for persistence tests.

### Ask first

- Adding or changing dependencies in `pom.xml` beyond the Testcontainers, Flyway, ArchUnit,
  and quality-plugin modules approved by this spec.
- Any schema change beyond the initial V1 Flyway migration (new or edited migration,
  constraint, index); migration tooling is fixed to Flyway.
- Changing an endpoint, status code, JSON field name, error member, problem type URN,
  pagination default/bound, or idempotency rule.
- Adding an endpoint, query parameter, request field, or response field.
- Changing CI configuration or test infrastructure.

### Never

- Add authentication, users, ownership, or multi-tenancy in V1.
- Add soft delete, undo, archiving, or hide completed tasks from the list/total.
- Accept client-supplied ids, client-supplied timestamps, or a direct `completedAt` field in
  request bodies.
- Leak exception messages, class names, stack traces, SQL, or database errors in responses.
- Commit credentials, tokens, `.env` files, or passwords.
- Use H2 or mocks for persistence-layer tests, or Hibernate schema generation.
- Disable, delete, or weaken tests or `CONSTRAINTS.md` thresholds to get a green build.
- Return a different error shape for any endpoint, or invent fields outside this spec without
  updating the spec.

---

## 10. Success Criteria

V1 is done when all of the following are true:

1. `POST /tasks` creates an open task with a server-generated UUID, trimmed title, and
   `completedAt: null`, returning `201` with `Location: /tasks/{uuid}` and the task body;
   every listed validation failure returns `400` with `errors`.
2. `GET /tasks` returns the paginated envelope `{items, page, size, total}` with defaults
   `page=0,size=20`, max `size=100`, creation-order sorting (`created_at ASC, id ASC`),
   out-of-range pages returning `200` with empty `items` and true `total`, and invalid
   parameters returning `400`.
3. `GET /tasks/{id}` returns `200`, `400` for a malformed UUID, or `404`; `PATCH /tasks/{id}`
   accepts `completed: true|false` (server stamps `completedAt` on open → completed and never
   on repeat; `false` clears it) plus optional trimmed `title`, and is idempotent;
   `DELETE /tasks/{id}` hard-deletes with `204` or returns `404`.
4. Completed tasks remain in `GET /tasks` and in `total`; reopening restores `completedAt` to
   `null`; no side effects occur on completion.
5. Every error response is `application/problem+json` RFC 9457 ProblemDetail with `type`,
   `title`, `status`, `detail`, `instance`; `errors` appears only on `400`; `405` includes
   `Allow`; `500` responses contain no internal details.
6. Repeating a `PATCH` request produces the same task representation (repeated
   `completed: true` preserves the stamped timestamp); repeating `DELETE` returns `404` with
   the task still absent; `POST` is documented and tested as non-idempotent.
7. `./mvnw test` passes with Docker: schema is created only by Flyway `V1__create_tasks.sql`
   with Hibernate `ddl-auto=validate`; controller, service, and repository tests cover every
   row of the status matrix and every rule above; persistence tests run against real
   PostgreSQL via Testcontainers; `TasksApiApplicationTests` passes without a pre-existing
   local database.
8. No endpoints, fields, parameters, or dependencies beyond this spec were added without
   approval; no auth/soft-delete/extra-fields scope crept in.
9. The implementation follows the verified Spring Boot 4.0 / Spring Framework 7.0 documented
   patterns, with cited URLs.

---

## 11. Out of Scope (Deferred / Non-Goals)

Explicitly excluded from V1. Captured here so they are neither silently built nor lost.

**From the intent document:**

- **Authentication, authorization, users, ownership, per-user task lists** — owner-only
  personal tool; no auth in V1.
- **Soft delete, undo, audit history, archiving** — hard delete only; completed tasks stay in
  the list.
- **Cursor/keyset pagination** — offset `page`/`size` only.
- **Public API versioning and backward-compatibility guarantees** — no `/v1` path or version
  header; breaking changes are allowed between V1 and any future version.

**Deferred by this spec:**

- **Additional API fields** (`description`, `dueDate`, `priority`, exposing `createdAt`,
  `updatedAt`, tags) — keep the API representation to `id`, `title`, `completedAt`; the
  internal `created_at` ordering column is never exposed; additive later.
- **Client-supplied completion timestamps / direct `completedAt` updates** — the server stamps
  `completedAt` on `completed: true`; clients cannot set or backdate it.
- **Completion history** — reopening clears `completedAt`; previous completion timestamps are
  not retained or audited.
- **Sorting, filtering, search** (by completion, title, date; `sort` parameter) — V1 always
  lists all tasks in creation order (`created_at, id`); ignored query parameters are not an
  API.
- **`POST` idempotency / `Idempotency-Key` header / duplicate suppression** — clients must
  handle ambiguous `POST` retries themselves in V1.
- **Conditional requests and concurrency control** (`ETag`, `If-Match`, version columns,
  optimistic locking) — last write wins in V1.
- **Bulk operations** (batch create/update/delete), `PUT` full replacement, partial field
  selection.
- **Rate limiting, CORS configuration, API keys, HTTPS termination** — deployment concerns
  outside this API.
- **OpenAPI/Swagger documentation, HATEOAS links, `totalPages`/`next`/`prev` metadata.**
- **Webhooks, events, background jobs, reminders, notifications.**
- **Caching or read replicas** — reads hit PostgreSQL directly.
- **Attachments/binary content, subtasks, lists/projects, multi-tenancy.**
- **UI/frontend** — API only.
- **Data seeding, import/export, admin endpoints.**
- **Custom `406 Not Acceptable` / content-negotiation behavior** beyond normal JSON and
  `application/problem+json` responses.

---

## 12. Open Questions

None. All open questions were resolved on 2026-12-25:

1. `CONSTRAINTS.md` — created at the repo root with default gates.
2. Schema management — Flyway `V1__create_tasks.sql` + `ddl-auto=validate`.
3. `PATCH` contract — `completed: true|false` with server-stamped `completedAt` on open →
   completed; optional `title` retained so title remains editable (confirmed).
4. Primary key — UUIDv4.
5. Title normalization — trimmed, non-blank, max 255 characters.
6. Internal `created_at` for creation-order pagination — confirmed.

---

## 13. References

Verified 2026-12-25 against the official docs for the versions in `pom.xml`:

- Spring Boot 4.0 reference — System Requirements (Java 17–27, Maven 3.6.3+):
  https://docs.spring.io/spring-boot/4.0/system-requirements.html
- Spring Boot 4.0 how-to — Execute Flyway Database Migrations on Startup
  (`spring-boot-starter-flyway`, `org.flywaydb:flyway-database-postgresql`,
  `classpath:db/migration`):
  https://docs.spring.io/spring-boot/4.0/how-to/data-initialization.html
- Spring Boot 4.0 reference — Error handling and Problem Details
  (`spring.mvc.problemdetails.enabled`, `@ControllerAdvice` with `ResponseEntityExceptionHandler`):
  https://docs.spring.io/spring-boot/4.0/reference/web/servlet.html#web.servlet.spring-mvc.error-handling
- Spring Framework 7.0 reference — Error Responses (`ProblemDetail`, RFC 9457,
  `application/problem+json`, `ResponseEntityExceptionHandler`, `instance` set from URL path,
  non-standard fields via properties):
  https://docs.spring.io/spring-framework/reference/7.0/web/webmvc/mvc-ann-rest-exceptions.html
- Spring Boot 4.0 reference — Testing Spring Boot Applications (`@WebMvcTest`,
  `@DataJpaTest`, `@AutoConfigureTestDatabase`, `@MockitoBean`, MockMvcTester):
  https://docs.spring.io/spring-boot/4.0/reference/testing/spring-boot-applications.html
- Spring Boot 4.0 reference — Testcontainers (`@ServiceConnection`,
  `spring-boot-testcontainers`):
  https://docs.spring.io/spring-boot/4.0/reference/testing/testcontainers.html
- Testcontainers for Java — PostgreSQL module:
  https://java.testcontainers.org/modules/databases/postgres/
- RFC 9457 — Problem Details for HTTP APIs (obsoletes RFC 7807):
  https://www.rfc-editor.org/rfc/rfc9457
