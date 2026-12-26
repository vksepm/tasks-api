# Tasks API V1 — Task Checklist

Full breakdown, acceptance criteria, and verification steps: `tasks/plan.md`.

## Phase 1: Foundation
- [ ] Task 1: Wire Testcontainers, Flyway, and the PostgreSQL schema
- [ ] Task 2: Task entity and repository
- [ ] Task 3: Request and response DTOs with boundary validation

### Checkpoint: Foundation
- [ ] `./mvnw test` passes (baseline cleared); Flyway schema validated
- [ ] Spotless and SpotBugs clean; no skipped tests
- [ ] Human review before service/HTTP work

## Phase 2: Service and HTTP happy paths
- [ ] Task 4: TaskService with clock, transactions, and idempotent PATCH
- [ ] Task 5: TaskController — POST create and GET by id (happy paths)
- [ ] Task 6: PATCH complete/title and DELETE endpoints
- [ ] Task 7: GET /tasks pagination

### Checkpoint: Core flows
- [ ] Valid-path CRUD, idempotency, delete, pagination proven by tests
- [ ] `./mvnw test`, Spotless, SpotBugs, ArchitectureTest pass
- [ ] Human review before error handling

## Phase 3: Error handling and contract completion
- [ ] Task 8: Problem Detail envelope for 404/405/415/500 and unmatched routes
- [ ] Task 9: 400 validation mapping and full status-matrix contract sweep

### Checkpoint: Contract complete
- [ ] Every SPEC §5.4 row and §5.5–§5.7 rule has a test
- [ ] Full test suite, Spotless, SpotBugs, ArchitectureTest, changed-coverage pass
- [ ] Human review before CI work

## Phase 4: CI
- [ ] Task 10: CI workflow enforcing all CONSTRAINTS gates (Ask-first approval)

### Checkpoint: Complete
- [ ] All SPEC §10 success criteria verified
- [ ] No scope creep or skipped/weak tests
- [ ] Human review and approval before merge
