# Intent: Tasks API v1

Confirmed: 2026-12-25

- **Outcome:** A CRUD API for tasks on the existing Spring Boot 4.0.0 + Postgres skeleton with a single global task list.
- **User:** The owner, via their own scripts / REST clients (Postman, etc.) — no third-party consumers.
- **Auth:** None in v1. No users or ownership; anonymous access to the global list.
- **Complete:** Sets a `completedAt` timestamp (null = open) via `PATCH /tasks/{id}`; idempotent, reversible, no side effects, completed tasks stay in the list.
- **Delete:** Hard delete; 204 on success, 404 if missing.
- **Pagination:** `GET /tasks?page=0&size=20` (0-indexed) returns `{"items": [...], "page": 0, "size": 20, "total": N}`; default size 20, max 100; out-of-range page returns empty `items` with real `total`.
- **Errors:** RFC 9457 Problem Details (`application/problem+json`) via `@RestControllerAdvice`, with `type`, `title`, `status`, `detail`, `instance`, plus `errors` for field-level 400s; 400 / 404 / 405 / 415 / 500 (no internals leaked).
- **Testing:** JUnit 5; `@WebMvcTest` for controllers, `@DataJpaTest` + Testcontainers (real Postgres) for persistence, plain Mockito unit tests for service logic.
- **Constraint:** Follow Spring Boot 4.0.0 official docs (docs.spring.io) and `CONSTRAINTS.md`; keep it lean and boring.
- **Out of scope for v1:** Authentication/authorization or per-user tasks, soft delete/undo/audit history, cursor pagination, public-API versioning/compatibility guarantees.
- **Still open (spec-level):** task fields beyond id/title/completedAt, sorting/filtering, schema/migration tooling.
