# Implementation Plan: Tasks API — V1

Source spec: `SPEC.md` (draft, awaiting approval; constraints in `CONSTRAINTS.md`)
Plan date: 2026-12-25

## Overview

Implement the V1 CRUD HTTP API for tasks on the existing Spring Boot 4.0.0 + PostgreSQL skeleton:
`POST /tasks`, `GET /tasks` (offset pagination), `GET /tasks/{id}`, `PATCH /tasks/{id}`
(completion command + optional title), and `DELETE /tasks/{id}`. All errors use one RFC 9457
Problem Detail envelope; persistence is real PostgreSQL 17 via Testcontainers with Flyway-only
schema management; business rules for idempotency and server timestamps live in `TaskService`;
CI enforces every `CONSTRAINTS.md` gate.

## Assumptions (confirmed 2026-12-25)

1. **CI provider is GitHub Actions.** No CI configuration or git remote exists yet; `.github/`
   is absent. The plan assumes GitHub Actions runner `ubuntu-latest` (Docker preinstalled for
   Testcontainers). `NVD_API_KEY` is available locally in the environment for dependency-check
   runs; CI still needs the same key configured as a repository secret (owner confirmed the key
   is set up and accessible). SPEC §9 makes CI changes Ask-first, so Task 10 needs explicit
   owner approval before the workflow is added.
2. **Title normalization location: SPEC §7 is authoritative (confirmed).** Trim and validate
   once at the DTO/HTTP boundary; do not trim again in the service or repository. Service tests
   verify the service stores the already-normalized title verbatim; trimming and whitespace-only
   rejection are tested at the DTO/controller boundary.
3. **DTOs live in `com.example.tasks.task.dto`.** SPEC §6 permits a small `task/dto` package
   when the records grow; V1 needs response, create, patch, and page DTOs. DTOs are not serialized
   from JPA entities.
4. **`PATCH` presence tracking uses a small presence-aware class in `task/dto` (confirmed)**
   with explicit presence flags rather than a record, because omitted vs explicit `null` must be
   distinguished for `title` and `completed`. Exact Jackson 3 API is verified against official
   docs before use.
5. **Build/test environment matches SPEC §2:** full OpenJDK 25 targeting `--release 21`, Docker
   available for Testcontainers, PostgreSQL container image pinned to `postgres:17-alpine`.
6. **Each task also clears the standing Definition of Done** in
   `.agents/skills/planning-and-task-breakdown/references/shared/definition-of-done.md` and the
   task-end gates in `CONSTRAINTS.md` (compile, Spotless, SpotBugs, `./mvnw test`, changed-line
   coverage for code tasks).

## Architecture Decisions

- **Package-by-feature:** `task` (entity, repository, service, controller, `task/dto`),
  `error` (`TaskNotFoundException`, `GlobalExceptionHandler`, request-validation exception),
  `config` (`ClockConfig`). Dependency direction: controller → service → repository → entity;
  no package cycles (`ArchitectureTest`).
- **Schema:** Flyway `V1__create_tasks.sql` is the only schema source, including in tests;
  Hibernate runs `ddl-auto=validate`. No H2, no schema generation, no `CommandLineRunner` seed.
- **Service is the transaction/timestamp boundary:** all `@Transactional` methods live on
  `TaskService`; `Clock` is injected everywhere; ids are `UUID.randomUUID()` before persist;
  the service returns DTOs and throws `TaskNotFoundException` for missing rows.
- **Boundary validation:** title stripping, Bean Validation, `PATCH` presence/type rules,
  pagination parsing, and UUID path parsing are enforced before the service; errors are mapped
  centrally in `GlobalExceptionHandler` into the single Problem Detail envelope.
- **Pagination:** offset `page`/`size` only, ordered by explicit repository method
  `created_at ASC, id ASC`; no client-controlled sort; total is an unfiltered count.
- **Idempotency:** `PATCH` stamps `completedAt` only on open → completed, never moves it on
  repeated `true`, clears it on `false`; `DELETE` is hard delete (`204`, repeat `404`);
  `POST` is intentionally non-idempotent.
- **Errors:** one `@RestControllerAdvice` extending `ResponseEntityExceptionHandler`; every
  error is `application/problem+json`; `instance` set explicitly from request path;
  `errors` only on 400; `500` logs server-side and returns a fixed generic body with no internals.
- **Framework patterns are doc-verified:** before implementing any Spring Boot 4.0 / Spring
  Framework 7.0 / Jackson 3 / Hibernate 7 / Testcontainers pattern, verify against the URLs in
  `SPEC.md` §13 (or the matching official docs) and cite the URL in the PR/code comment.

## Dependency Graph

```
Task 1 (Testcontainers + Flyway + config + context test)  [clears accepted baseline failure]
   ├── Task 2 (entity + repository + repo tests)
   │      └── Task 4 (service + clock + idempotency)
   │             ├── Task 5 (controller: POST + GET /{id})
   │             │      ├── Task 6 (PATCH complete/title + DELETE)
   │             │      └── Task 7 (GET /tasks pagination)  ← also needs Task 2 paging query
   │             └── Task 8 (ProblemDetail envelope: 404/405/415/500/unmatched)
   │                    └── Task 9 (400 validation mapping + full status-matrix sweep)
   └── Task 3 (DTOs + normalization/validation + unknown-field policy)
          ├── Task 4
          └── Task 9

Tasks 5-7 depend on 3/4; Tasks 8-9 complete all error-path acceptance for 5-7.
Task 10 (CI) depends on Tasks 1-9 and owner approval (Ask-first).
```

## Task List

### Phase 1: Foundation

#### Task 1: Wire Testcontainers, Flyway, and the PostgreSQL schema
- [x] Task 1 complete

**Description:** Add the spec-approved Flyway and Testcontainers dependencies, create the V1
migration and datasource/JPA config, add the shared PostgreSQL 17 test container, and back
`TasksApiApplicationTests` with it so the known baseline context-load failure is cleared first.

**Acceptance criteria:**
- [x] `pom.xml` adds only the approved entries: `spring-boot-testcontainers` (test),
  `testcontainers-postgresql` (test), `testcontainers-junit-jupiter` (test),
  `spring-boot-starter-flyway`, `flyway-database-postgresql` (runtime), plus the owner-approved
  `spring-boot-starter-test` (test scope) for IDE test discovery; no other dependency changes.
- [x] `src/main/resources/db/migration/V1__create_tasks.sql` matches SPEC §4 exactly: `id UUID
  PRIMARY KEY`, `title VARCHAR(255) NOT NULL CHECK (title = btrim(title) AND btrim(title) <> '')`,
  `completed_at TIMESTAMPTZ NULL`, `created_at TIMESTAMPTZ NOT NULL DEFAULT now()`.
- [x] `application.properties` sets `spring.jpa.hibernate.ddl-auto=validate`; Flyway uses the
  default `classpath:db/migration`; no credentials, URLs with passwords, or secrets are committed.
- [x] `PostgresTestSupport` defines a shared static `postgres:17-alpine` container with
  `@ServiceConnection` (test package names verified against Boot 4.0 docs).
- [x] `TasksApiApplicationTests` starts the context against Testcontainers PostgreSQL with the
  Flyway migration applied; no H2, no local database, no Hibernate schema generation.
- [x] Framework patterns verified against cited official docs URLs (Boot 4 Flyway how-to,
  Testcontainers testing reference, PostgreSQL module docs).

**Verification:**
- [x] `./mvnw test` passes with Docker; the baseline `contextLoads` failure is gone.
- [x] `./mvnw spotless:check` and `./mvnw compile spotbugs:check` pass.
- [x] Manual check: startup log shows Flyway applying `V1__create_tasks.sql` and Hibernate
  validating the schema (no DDL generation).

**Dependencies:** None

**Files likely touched:**
- `pom.xml`
- `src/main/resources/db/migration/V1__create_tasks.sql`
- `src/main/resources/application.properties`
- `src/test/java/com/example/tasks/support/PostgresTestSupport.java`
- `src/test/java/com/example/tasks/TasksApiApplicationTests.java`

**Estimated scope:** Medium (5 files)

---

#### Task 2: Task entity and repository
- [x] Task 2 complete

**Description:** Map the internal `Task` JPA entity to `tasks` with an application-assigned UUID
(no `@GeneratedValue`), add the Spring Data repository with an explicit creation-order paged
query, and prove real-PostgreSQL behavior in a Testcontainers `@DataJpaTest`.

**Acceptance criteria:**
- [x] `Task` maps `UUID id` (assigned before persist, no generator/sequence), `String title`,
  `Instant completedAt`, `Instant createdAt`; no extra columns or mapping features; entity is
  internal and never returned from the controller.
- [x] `TaskRepository` extends `JpaRepository<Task, UUID>` and exposes an explicit paged query
  ordered by `created_at ASC, id ASC` (no client-supplied `Sort`); point lookup, count and
  delete come from the base repository.
- [x] Assigned-id save behavior is verified against Hibernate/Spring Data JPA docs (no sequence,
  no unexpected merge/extra query semantics relied on).
- [x] `TaskRepositoryTest` uses `@DataJpaTest`, `@AutoConfigureTestDatabase(replace = NONE)`,
  and the shared Spring-managed `@ServiceConnection` container (Boot 4 docs recommend
  Spring-managed container beans over JUnit `@Testcontainers` for cached contexts:
  https://docs.spring.io/spring-boot/4.0/reference/testing/testcontainers.html); Flyway is the
  only schema source and tests roll back.
- [x] Repository tests cover: UUID round-trip without sequence, `created_at` persistence,
  `completed_at` `null` and UTC instant round-trip, ordering `created_at, id` across multiple
  rows including a same-instant tie broken by `id`, count, delete, and database check-constraint
  rejection of untrimmed/blank/over-length titles (after flush).

**Verification:**
- [x] `./mvnw test -Dtest=TaskRepositoryTest` passes.
- [x] Full `./mvnw test`, `./mvnw spotless:check`, `./mvnw compile spotbugs:check` pass.
- [x] Manual check: test report shows real PostgreSQL container (`postgres:17-alpine`), zero
  skipped tests.

**Dependencies:** Task 1

**Files likely touched:**
- `src/main/java/com/example/tasks/task/Task.java`
- `src/main/java/com/example/tasks/task/TaskRepository.java`
- `src/test/java/com/example/tasks/task/TaskRepositoryTest.java`

**Estimated scope:** Medium (3 files)

---

#### Task 3: Request and response DTOs with boundary validation
- [x] Task 3 complete

**Description:** Create the API boundary types: `TaskResponse`, `CreateTaskRequest`, and the
presence-aware `PatchTaskRequest` class in `task/dto`, with title normalization/validation,
strict unknown-field rejection, and `completed` boolean type rules. (`PageResponse` is added
with pagination in Task 7.)

**Acceptance criteria:**
- [x] `TaskResponse` has exactly `id`, `title`, `completedAt`; serializes all three fields
  (including `completedAt: null`), renders non-null `completedAt` as UTC ISO-8601 with `Z`, and
  never exposes `createdAt` (Jackson 3 behavior verified against docs).
- [x] `CreateTaskRequest` strips `title` with `String.strip()` before validation/storage,
  enforces non-blank and `<= 255` characters on the trimmed value, and accepts exactly 255
  trimmed characters.
- [x] `PatchTaskRequest` distinguishes omitted vs explicit values for `title` and `completed`:
  trims/validates present `title` (non-null string, non-blank, `<= 255` after strip), rejects
  explicit `"title": null`, non-boolean/`null` `completed`, and detects an empty `{}` as a
  whole-body error (`$`).
- [x] Strict unknown-property handling is configured so unknown JSON fields (including `id`,
  `completed`, `completedAt` on `POST`; `completedAt` on `PATCH`) are rejected rather than
  silently ignored; the exact Boot 4/Jackson 3 property or customizer is doc-verified.
- [x] Unit tests cover trimming boundaries (255/256, surrounding whitespace, whitespace-only),
  Bean Validation behavior on create, omitted vs explicit `null` on patch, empty patch body,
  wrong types for `completed` and `title`, and unknown-property rejection.

**Verification:**
- [x] `./mvnw test -Dtest=TaskDtosTest` passes.
- [x] Full `./mvnw test`, `./mvnw spotless:check`, `./mvnw compile spotbugs:check` pass.
- [x] Manual check: serialized `TaskResponse` JSON contains exactly the three API fields and a
  `Z`-suffixed timestamp when completed.

**Dependencies:** Task 1 (can run in parallel with Task 2 after Task 1)

**Files likely touched:**
- `src/main/java/com/example/tasks/task/dto/TaskResponse.java`
- `src/main/java/com/example/tasks/task/dto/CreateTaskRequest.java`
- `src/main/java/com/example/tasks/task/dto/PatchTaskRequest.java`
- `src/main/resources/application.properties` (strict unknown-property setting, if
  property-based)
- `src/test/java/com/example/tasks/task/dto/TaskDtosTest.java`

**Estimated scope:** Medium (5 files)

### Checkpoint: Foundation (after Tasks 1–3)

- [x] Full `./mvnw test` passes with Docker; baseline failure cleared.
- [x] Flyway-only schema validated by Hibernate; repository works against PostgreSQL 17.
- [x] DTO normalization, presence, and validation rules verified by unit tests.
- [x] Spotless and SpotBugs clean on changed files; no tests skipped/disabled.
- [x] Review with human before proceeding to service/HTTP work.

### Phase 2: Service and HTTP happy paths

#### Task 4: TaskService with clock, transactions, and idempotent PATCH
- [x] Task 4 complete

**Description:** Implement the transactional service: create/get/patch/delete, server-owned
timestamps from an injected `Clock`, UUID generation, `TaskNotFoundException`, and the
completion idempotency state machine. Add `ClockConfig` and service unit tests with Mockito and
a controllable test clock.

**Acceptance criteria:**
- [x] `ClockConfig` exposes `Clock.systemUTC()`; `TaskService` receives it via constructor
  injection and never calls `Instant.now()` directly (also verified for all task code).
- [x] `create`: generates `UUID.randomUUID()`, sets `createdAt` from the clock and
  `completedAt = null`, saves, and returns `TaskResponse`; repeated calls create distinct tasks
  (non-idempotent).
- [x] `get`/`patch`/`delete` throw `TaskNotFoundException` (with the id) when the row is absent;
  no save/delete is attempted on missing rows.
- [x] `patch` applies: present title (same trimmed value is a no-op; never touches `completedAt`
  or `createdAt`), `completed=true` stamps `clock.instant()` only when `completedAt` is currently
  `null` (repeated `true`, even with the clock advanced, preserves the original timestamp),
  `completed=false` clears it to `null` (repeat on open is a no-op), both fields together, and
  complete → reopen → complete stamps a fresh timestamp.
- [x] All transaction boundaries are on `TaskService`; controller performs no persistence calls;
  writes are committed before the response is returned.
- [x] `TaskServiceTest` is plain JUnit 5 + `@ExtendWith(MockitoExtension.class)` with a
  fixed/advancing `Clock` and covers every rule above, including clock stamping and no-op saves.

**Verification:**
- [x] `./mvnw test -Dtest=TaskServiceTest` passes.
- [x] Full `./mvnw test`, `./mvnw spotless:check`, `./mvnw compile spotbugs:check` pass.
- [x] Manual check: grep confirms no `Instant.now()` in main sources; `ArchitectureTest` has no
  cycles.

**Dependencies:** Tasks 2, 3

**Files likely touched:**
- `src/main/java/com/example/tasks/config/ClockConfig.java`
- `src/main/java/com/example/tasks/error/TaskNotFoundException.java`
- `src/main/java/com/example/tasks/task/TaskService.java`
- `src/test/java/com/example/tasks/task/TaskServiceTest.java`

**Estimated scope:** Medium (4 files)

---

#### Task 5: TaskController — POST create and GET by id (happy paths)
- [x] Task 5 complete

**Description:** Create the REST controller with `POST /tasks` and `GET /tasks/{id}`: JSON
binding, validation hookup, `201` + `Location: /tasks/{uuid}` + created body, and `200` task
body. Error-path assertions for these endpoints are completed in Tasks 8–9.

**Acceptance criteria:**
- [x] `TaskController` is `@RestController` + `@RequestMapping("/tasks")` with constructor
  injection of `TaskService`; no error bodies are built in the controller.
- [x] `POST /tasks` accepts `CreateTaskRequest`, returns `201 Created`, `Location:
  /tasks/{id}`, `Content-Type: application/json`, and the created open task representation;
  whitespace around `title` is trimmed before the service call.
- [x] `GET /tasks/{id}` binds the path variable as `UUID` and returns `200` with the task
  representation; unknown/malformed/missing error branches are covered in Task 9.
- [x] `TaskControllerTest` uses `@WebMvcTest(TaskController.class)` with `@MockitoBean
  TaskService` (Boot 4 package names verified) and MockMvc (MockMvcTester preferred) and proves
  routing, `Location`, JSON shape/fields, trimmed-title delegation, and `200` retrieval.

**Verification:**
- [x] `./mvnw test -Dtest=TaskControllerTest` passes.
- [x] Full `./mvnw test`, `./mvnw spotless:check`, `./mvnw compile spotbugs:check` pass.
- [x] Manual check: controller test confirms response JSON has only `id`, `title`,
  `completedAt`.

**Dependencies:** Tasks 3, 4

**Files likely touched:**
- `src/main/java/com/example/tasks/task/TaskController.java`
- `src/test/java/com/example/tasks/task/TaskControllerTest.java`

**Estimated scope:** Small (2 files)

---

#### Task 6: PATCH complete/title and DELETE endpoints
- [x] Task 6 complete

**Description:** Add `PATCH /tasks/{id}` (presence-aware title/completed update passed to the
service) and `DELETE /tasks/{id}` (`204` empty body). Boundary validation rejects invalid patch
bodies before the service is called; mapping those failures to the Problem Detail envelope and
the full error-path assertions land in Task 9.

**Acceptance criteria:**
- [x] `PATCH /tasks/{id}` accepts `PatchTaskRequest`, validates at least one of `title` or
  `completed` is present, trims `title`, rejects explicit nulls/blank/over-length titles and
  non-boolean/null `completed` before invoking the service, and returns `200` with the full
  updated task.
- [x] `DELETE /tasks/{id}` delegates the hard delete and returns `204 No Content` with an empty
  body.
- [x] Controller tests prove: `completed: true|false`, title-only, both fields, and repeat
  requests delegate correctly and return the service representation; invalid bodies
  (`{}`, `"title": null`, whitespace/too-long title, string/number/null `completed`,
  unknown `completedAt`) never invoke the service; `DELETE` returns `204`.
- [x] Controller tests are extended in Task 9 for the corresponding `400`/`404`/`415` envelopes.

**Verification:**
- [x] `./mvnw test -Dtest=TaskControllerTest` passes.
- [x] Full `./mvnw test`, `./mvnw spotless:check`, `./mvnw compile spotbugs:check` pass.
- [x] Manual check: `DELETE` response has empty body and status 204.

**Dependencies:** Task 5

**Files likely touched:**
- `src/main/java/com/example/tasks/task/TaskController.java`
- `src/test/java/com/example/tasks/task/TaskControllerTest.java`

**Estimated scope:** Medium (2 files edited)

---

#### Task 7: GET /tasks pagination
- [x] Task 7 complete

**Description:** Add the paginated list envelope and endpoint: `PageResponse`, service list
delegation to the creation-ordered repository query, query parameter handling with defaults
and bounds (`page >= 0`, `1 <= size <= 100`), and controller/service tests. Error-envelope
assertions for invalid query parameters are completed in Task 9.

**Acceptance criteria:**
- [x] `PageResponse` has exactly `items`, `page`, `size`, `total`; `items` contains
  `TaskResponse` objects; completed tasks are included; `total` is the unfiltered count.
- [x] `TaskService` list method delegates with `PageRequest.of(page, size)` to the repository's
  explicit `created_at ASC, id ASC` query and maps entities to DTOs.
- [x] `GET /tasks` defaults to `page=0,size=20`; empty parameters use defaults; echoes effective
  `page`/`size`; `page` past the end returns `200` with `items: []` and real `total`; `size=100`
  is accepted; `page < 0`, `size < 1`, `size > 100`, or non-integer values are rejected (never
  clamped/rounded) with field errors for each invalid parameter; unknown query parameters are
  ignored.
- [x] Controller slice tests cover defaults, explicit values, empty parameters, `size=100`, page
  past end, and completed tasks; service tests verify `PageRequest` delegation and mapping;
  repository ordering is covered in Task 2.

**Verification:**
- [x] `./mvnw test -Dtest=TaskControllerTest,TaskServiceTest,TaskRepositoryTest` passes.
- [x] Full `./mvnw test`, `./mvnw spotless:check`, `./mvnw compile spotbugs:check` pass.
- [x] Manual check: response JSON keys are exactly `items`, `page`, `size`, `total`; item keys
  are exactly `id`, `title`, `completedAt`.

**Dependencies:** Tasks 2, 4, 5

**Files likely touched:**
- `src/main/java/com/example/tasks/task/dto/PageResponse.java`
- `src/main/java/com/example/tasks/task/TaskService.java`
- `src/test/java/com/example/tasks/task/TaskServiceTest.java`
- `src/main/java/com/example/tasks/task/TaskController.java`
- `src/test/java/com/example/tasks/task/TaskControllerTest.java`

**Estimated scope:** Medium (5 files)

### Checkpoint: Core flows (after Tasks 4–7)

- [x] Valid-path CRUD, completion/reopen idempotency, title updates, hard delete, and pagination
  work end-to-end in the controller/service/repository tests.
- [x] Fixed-clock service tests prove timestamp stamping/preservation rules.
- [x] `./mvnw test`, Spotless, SpotBugs, and `ArchitectureTest` pass with zero skips.
- [ ] Review with human before error-handling work.

### Phase 3: Error handling and contract completion

#### Task 8: Problem Detail envelope for 404/405/415/500 and unmatched routes
- [x] Task 8 complete

**Description:** Add the single `@RestControllerAdvice` extending
`ResponseEntityExceptionHandler` that produces RFC 9457 `ProblemDetail` for every non-validation
error path: missing task, unmatched route, unsupported method, unsupported media type, and
unexpected failures. All responses are `application/problem+json`; `instance` is set explicitly
from the request path (no query string); `500` is a fixed generic body with server-side logging.

**Acceptance criteria:**
- [x] `GlobalExceptionHandler` maps: `TaskNotFoundException` → 404 with
  `urn:tasks-api:problem:not-found`, title `Not Found`, detail referencing the missing task id;
  `NoResourceFoundException`/unmatched paths → 404 with the same problem type/title and safe
  detail; `HttpRequestMethodNotSupportedException` → 405 with
  `urn:tasks-api:problem:method-not-allowed`, title `Method Not Allowed`, correct `Allow` header
  listing supported methods; `HttpMediaTypeNotSupportedException` → 415 with
  `urn:tasks-api:problem:unsupported-media-type`, title `Unsupported Media Type`, fixed detail
  `Content type is not supported. Use application/json.`
- [x] Catch-all `Exception` → 500 with `urn:tasks-api:problem:internal-error`, title
  `Internal Server Error`, detail `An unexpected error occurred.`; logs the exception
  server-side; response never contains exception messages, class names, stack traces, SQL, or
  database details.
- [x] All error statuses serve `Content-Type: application/problem+json`, include `status`,
  `instance` (without query string), `type`, `title`, `detail`, and omit `errors`; the Boot
  default error shape is never returned for API paths, including unmatched routes.
- [x] Other Spring MVC/`ErrorResponse` exceptions go through the base class's mapping and still
  use the single envelope; `instance` behavior is independent of Framework defaults.
- [x] Controller tests cover: missing task 404, unmatched paths (`/healthz`,
  `/tasks/{id}/sub`) 404, unsupported methods on `/tasks` and `/tasks/{id}` 405 + `Allow`,
  non-JSON and missing `Content-Type` on `POST`/`PATCH` 415, and a mocked service runtime
  exception producing the generic 500 body (assert no exception text/class/SQL leaks).

**Verification:**
- [x] `./mvnw test -Dtest=TaskControllerTest` passes.
- [x] Full `./mvnw test`, `./mvnw spotless:check`, `./mvnw compile spotbugs:check` pass.
- [x] Manual check: every error test asserts `application/problem+json`, `type`, `title`,
  `status`, `detail`, and `instance`.

**Dependencies:** Tasks 4, 5, 6 (endpoints present); can overlap Task 7

**Files likely touched:**
- `src/main/java/com/example/tasks/error/GlobalExceptionHandler.java`
- `src/test/java/com/example/tasks/task/TaskControllerTest.java`
- `src/test/java/com/example/tasks/error/GlobalExceptionHandlerTest.java` (optional if advice
  needs direct slice tests)

**Estimated scope:** Medium (2–3 files)

---

#### Task 9: 400 validation mapping and full status-matrix contract sweep
- [x] Task 9 complete

**Description:** Map all request-validation and parsing failures into the 400 Problem Detail
`errors` array, enforce validation-before-lookup ordering, and close every remaining row of the
SPEC §5.4 matrix and §8 required-coverage list across all endpoints.

**Acceptance criteria:**
- [x] Handler maps to 400 with `urn:tasks-api:problem:bad-request`, title `Bad Request`, and
  `errors: [{field, message}]`: `MethodArgumentNotValidException` (all field violations),
  custom validation exceptions (all field errors, including both invalid `page` and `size`, and
  all patch errors), `HttpMessageNotReadableException` (malformed JSON → field `$`; unknown
  field → the unknown property name; wrong type for `title`/`completed` → that field),
  `MethodArgumentTypeMismatchException` (malformed UUID path → `id`; non-integer `page`/`size`
  → parameter name), and empty `PATCH` object → `$`.
- [x] Validation runs before resource lookup: `PATCH /tasks/{nonexistent-uuid}` with an invalid
  body returns 400; failed writes never invoke the service and leave stored state unchanged.
- [x] `POST`/`PATCH` error cases from SPEC §8 are tested: missing/whitespace/non-string/over-255
  title; 255 accepted; unknown fields (`id`, `completed`, `completedAt`); malformed JSON; wrong
  or missing `Content-Type`; `PATCH` string/number/`null` `completed`, `title: null`, `{}`,
  missing task 404, malformed id 400, failed patch leaves task unchanged.
- [x] Pagination tests cover `page=-1`, non-numeric, `size=0`, `size=101`, non-numeric, and both
  invalid together → 400 with `errors` entries for each; `size=100` accepted.
- [x] `GET`/`DELETE`/`PATCH` malformed UUID `400` with field `id`; missing task `404`;
  `DELETE` repeat `404` (state stays absent); duplicate `POST` titles both succeed; completed
  tasks remain in `items`/`total`.
- [x] Every row and note in SPEC §5.4 has an automated test; §5.5 error members and
  `errors`-only-on-400 rule are asserted across all statuses; `detail` never contains
  internals.

**Verification:**
- [x] `./mvnw test` passes; test report shows 0 failures/errors/skipped.
- [x] `./mvnw spotless:check`, `./mvnw compile spotbugs:check` pass.
- [x] `python3 scripts/check-changed-coverage.py --base main` reports PASS with changed lines
  >= 80% (report generated by `./mvnw test`).
- [x] Manual check: map each SPEC §5.4 cell and §8 bullet to a passing test name; contract
  check greps for disabled tests and test-skip flags return no matches.

**Dependencies:** Tasks 3, 6, 7, 8

**Files likely touched:**
- `src/main/java/com/example/tasks/error/GlobalExceptionHandler.java`
- `src/main/java/com/example/tasks/error/RequestValidationException.java` (if not already
  introduced with the first controller validation)
- `src/main/java/com/example/tasks/task/TaskController.java`
- `src/test/java/com/example/tasks/task/TaskControllerTest.java`
- `src/test/java/com/example/tasks/task/TaskDtosTest.java` (validation edge additions, if needed)

**Estimated scope:** Medium (4–5 files)

### Checkpoint: Contract complete (after Tasks 8–9)

- [x] Every SPEC §5.4 endpoint/status row and every §5.5–§5.7 rule has an automated test.
- [x] All error responses are `application/problem+json` Problem Detail; no Boot default error
  shape; 500 leaks nothing.
- [x] Full `./mvnw test`, Spotless, SpotBugs, `ArchitectureTest`, and changed-line coverage gate
  pass; no skipped tests or TODO stubs.
- [x] Review with human before CI work.

### Phase 4: CI

#### Task 10: CI workflow enforcing all CONSTRAINTS gates
- [x] Task 10 complete (owner approved 2026-12-25)

**Description:** Add the CI pipeline (assumed GitHub Actions; confirm provider) that runs every
quality gate in `CONSTRAINTS.md` on push and pull request, with Docker available for
Testcontainers, full JDK 25 targeting 21, and `NVD_API_KEY` supplied from a repository secret.
`SONATYPE_OSS_INDEX_TOKEN` (optional Sonatype Guide PAT) enables the supplemental OSS Index
analyzer when supplied as an environment variable locally and as a repository secret in CI.
This is an Ask-first change per SPEC §9 and `CONSTRAINTS.md` planned gates.

**Acceptance criteria:**
- [x] Workflow has checkout with full history (needed for the coverage merge-base), full JDK 25
  setup (Temurin or equivalent, not JRE-only), Maven cache, and runs on `ubuntu-latest`.
- [x] Gates run and fail the job on violation: `./mvnw -B test` (D1 compile + D6 ArchUnit +
  contract tests + JaCoCo), `./mvnw -B spotless:check` (D2), `./mvnw -B compile spotbugs:check`
  (D3), `python3 scripts/check-changed-coverage.py --base main` with exit code 2 treated as
  failure (D4), `./mvnw -B org.owasp:dependency-check-maven:check` with `NVD_API_KEY` and
  optional `SONATYPE_OSS_INDEX_TOKEN` from secrets and no secret values in logs (D5).
- [x] Planned contract gates run: disabled-test scan, test-skip-flag scan (verify the
  `CONSTRAINTS.md` grep regex actually detects `@Disabled`/`Assumptions.` before relying on it),
  and gitleaks scan (`gitleaks dir . --redact --no-banner` or pinned action).
- [x] Coverage base works on PRs: local `main` ref is fetched/available (or `--base origin/main`
  with the matching ref) and the script runs after tests have produced JaCoCo XML.
- [x] No secrets or credentials in the workflow file; action versions pinned and verified;
  owner has approved CI configuration, `NVD_API_KEY` is available in the local environment,
  and the repository secret of the same name is configured for CI.
- [x] An API contract coverage step/checklist ensures 100% of SPEC §5.4 rows remain covered.

**Verification:**
- [x] Workflow YAML parses cleanly (e.g., `actionlint` if available); all commands match
  `CONSTRAINTS.md`/SPEC §3.
- [ ] If a remote is available: push/PR run is green and a deliberate gate violation fails.
  (Blocked: no git remote is configured in this repository.)
- [x] Manual check: secrets referenced only via `${{ secrets.NVD_API_KEY }}` and
  `${{ secrets.SONATYPE_OSS_INDEX_TOKEN }}` / env, never echoed.

**Dependencies:** Tasks 1–9; owner approval (Ask-first)

**Files likely touched:**
- `.github/workflows/ci.yml`

**Estimated scope:** Small (1 file)

### Checkpoint: Complete

- [x] All SPEC §10 success criteria (1–9) verified with evidence.
- [x] Full `./mvnw test`, Spotless, SpotBugs, dependency-check, changed-line coverage, and CI
  workflow green (or documented blocker if no remote/secret).
  (Local gates green; push/PR run blocked: no git remote is configured.)
- [x] No scope creep: no extra endpoints/fields/parameters/dependencies, no auth or soft delete.
- [x] Framework patterns cited with official docs URLs in PR/code comments.
- [ ] Human review and approval before merge.

## Risks and Mitigations

| Risk | Impact | Mitigation |
|------|--------|------------|
| Spring Boot 4.0 / Spring Framework 7.0 / Jackson 3 APIs differ from Boot 3 habits (test-slice packages, `@MockitoBean`, Jackson 3 exception types/package, `ProblemDetail` behavior, strict unknown-property property name) | High — compile failures or contract drift | Verify each pattern against `SPEC.md` §13 official docs before implementing; cite URLs in PR/code comments; write small spike tests early (Tasks 1, 3, 8). |
| Testcontainers/Docker unavailable or slow in CI/local | Medium — persistence tests fail or suite exceeds 90 s | Pin `postgres:17-alpine`, one shared static container, reuse across tests; CI runner has Docker; do not skip tests when Docker is missing. |
| `PATCH` presence tracking and unknown-field error field names do not map cleanly through a DTO | High — cannot distinguish omitted vs null or emit unknown field name | Validate design with a Jackson 3 deserialization test in Task 3 (explicit null vs omitted, `completedAt` unknown); use a presence-aware class or custom Jackson handling if needed; handler extracts unknown-property name in Task 9. |
| `CONSTRAINTS.md` disabled-test grep uses `\|` with `grep -E` and may not match `@Disabled` | Medium — false-green contract gate | Test the regex against a dummy match before wiring CI; use an equivalent verified pattern in CI and record the issue for owner if `CONSTRAINTS.md` needs correction. |
| NVD online sync rate-limited (HTTP 429) without `NVD_API_KEY` | Medium — D5 fails in CI | Require repository secret `NVD_API_KEY`; confirm in Ask-first approval; never commit the key; verify cached/offline behavior if needed. |
| No git remote/CI provider yet | Medium — Task 10 cannot be executed or verified end-to-end | Treat provider as assumption/open question; owner confirms before Task 10; workflow can still be validated locally (YAML/actionlint). |
| SPEC §7 vs §8 title-normalization inconsistency | Medium — service tests may assert wrong layer | Assumption 2: normalize/validate at DTO boundary; service trusts input. Confirm with owner; if service must also reject, update `SPEC.md` first per constraints. |
| Spring's `Allow` header generation order/methods differ from spec example | Low — test flakiness | Verify Boot 4 behavior against docs; assert supported-method set/semantics as documented in SPEC §5.4. |
| Entity `save()` with assigned UUID performs merge/extra select | Low — unnecessary query or subtle behavior | Verify Spring Data JPA assigned-id behavior in Task 2 docs; test repository save/round-trip; prefer explicit persist semantics only if documented and justified. |
| Changed-line coverage script requires `main` merge-base and `target/site/jacoco/jacoco.xml` | Low — exit 2 misread as pass | Treat exit 2 as failure in CI; fetch `main` ref; run after `./mvnw test`; verify locally per task. |

## Parallelization Opportunities

- **Safe to parallelize:** Task 2 (persistence) and Task 3 (DTOs) after Task 1; error-handler
  test authoring can overlap late pagination work if controller contract is fixed.
- **Must be sequential:** Task 1 before all DB-dependent work; Task 4 after entity/repository
  and DTO contracts; Task 10 after all code gates are reliably green.
- **Needs coordination:** Controller/service/DTO contract (field presence, error field names,
  validation exception shape) must be agreed before Tasks 5–9 split; CI changes require owner
  approval.

## Open Questions

None. All planning questions were resolved on 2026-12-25:

- **CI provider and credentials:** CI provider is GitHub Actions; `NVD_API_KEY` is available in
  the local environment and will be configured as a repository secret for CI. `SONATYPE_OSS_INDEX_TOKEN`
  (Sonatype Guide PAT, added 2026-12-26 at owner request) is configured locally in the environment
  and should also be added as a repository secret to enable the supplemental OSS Index analyzer
  in CI. Task 10 remains Ask-first per SPEC §9 before workflow configuration is added.
- **Title validation layer:** confirmed — trim/validate only at the HTTP boundary per SPEC §7;
  no service-side rejection.
- **`PATCH` presence DTO shape:** confirmed — small presence-aware class in `task/dto`.
