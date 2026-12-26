# Tasks API V1 — Task Checklist

Full breakdown, acceptance criteria, and verification steps: `tasks/plan.md`.

## Phase 1: Foundation
- [x] Task 1: Wire Testcontainers, Flyway, and the PostgreSQL schema
- [x] Task 2: Task entity and repository
- [x] Task 3: Request and response DTOs with boundary validation

### Checkpoint: Foundation
- [x] `./mvnw test` passes (baseline cleared); Flyway schema validated
- [x] Spotless and SpotBugs clean; no skipped tests
- [x] Human review before service/HTTP work

## Phase 2: Service and HTTP happy paths
- [x] Task 4: TaskService with clock, transactions, and idempotent PATCH
- [x] Task 5: TaskController — POST create and GET by id (happy paths)
- [x] Task 6: PATCH complete/title and DELETE endpoints
- [x] Task 7: GET /tasks pagination

### Checkpoint: Core flows
- [x] Valid-path CRUD, idempotency, delete, pagination proven by tests
- [x] `./mvnw test`, Spotless, SpotBugs, ArchitectureTest pass
- [ ] Human review before error handling

## Phase 3: Error handling and contract completion
- [x] Task 8: Problem Detail envelope for 404/405/415/500 and unmatched routes
- [x] Task 9: 400 validation mapping and full status-matrix contract sweep

### Checkpoint: Contract complete
- [x] Every SPEC §5.4 row and §5.5–§5.7 rule has a test
- [x] Full test suite, Spotless, SpotBugs, ArchitectureTest, changed-coverage pass
- [x] Human review before CI work

## Phase 4: CI
- [x] Task 10: CI workflow enforcing all CONSTRAINTS gates (owner approved 2026-12-25)

### Checkpoint: Complete
- [x] All SPEC §10 success criteria verified
- [x] No scope creep or skipped/weak tests
- [ ] Human review and approval before merge
