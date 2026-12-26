# Constraints

Last reviewed: 2026-12-25 by owner (reasonable defaults; revisit after the first
implementation slice)

These are the project's quality gates. They apply to all changes. When this file and a
convenience command disagree, this file wins. Tightening a constraint is welcome; loosening
one requires owner approval and a note in the commit message.

## Floor (always enforced, no setup required)

- No skipped, disabled, or deleted tests to make a change pass. An intentional skip needs a
  reason in the commit message; do not add `@Disabled`, `@Ignore`, `Assumptions.*`, or
  `maven.test.skip` to get a green build.
- No unimplemented stubs or placeholders: no `throw new UnsupportedOperationException("TODO")`,
  no empty `catch {}`, no `TODO` standing where `SPEC.md` requires behavior.
- No silencing checks: no warning-suppression annotations (`@SuppressWarnings`, `@SuppressFBWarnings`)
  without an explanatory comment, no compiler-plugin changes that hide errors, and no
  weakening of error handling.
- No secrets in source, config, tests, logs, or commit messages: no passwords, tokens, API
  keys, or real connection strings. Local development uses environment variables.
- API error responses never leak internals: no exception messages, class names, stack
  traces, SQL, or database errors. Unexpected failures return the fixed generic 500 body.
- Follow `SPEC.md`. If behavior must change, update `SPEC.md` first.
- Spring Boot 4.0 / Spring Framework 7.0 patterns must be verified against `docs.spring.io`
  before implementation, with the URL cited in code comments or the PR.
- This file is not weakened to make a change pass. If a gate blocks you, fix the code or add
  a time-boxed exception entry below with owner approval.

## Enforced with numbers

| Dimension | Rule | Checked by | Runs at |
|-----------|------|-----------|---------|
| Compilation | Zero compiler errors at `--release 21` | `./mvnw -o -q test-compile` | every edit / task end |
| Tests | 0 failures, 0 errors, 0 skipped | `./mvnw test` (requires Docker) | task end, CI |
| Disabled tests | 0 matches in test sources | `! grep -rnE '@Disabled\|@Ignore\|Assumptions\.' src/test/java` | review, CI |
| Test-skip flags | 0 matches in `pom.xml` | `! grep -nE 'skipTests\|maven\.test\.skip' pom.xml` | review, CI |
| API contract coverage | 100% of the endpoint/status rows in `SPEC.md` §5.4 have an automated test | `./mvnw test` plus review against `SPEC.md` §5.4 | review, CI |

Why these numbers: a compiling, non-skipped suite is the minimum evidence that a change works,
and every documented status code is a promised contract. There is no arbitrary code-coverage
percentage in the gate until JaCoCo is wired (see Planned gates).

**Known baseline (2026-12-25):** `./mvnw test` currently fails only in the pre-existing
`TasksApiApplicationTests.contextLoads` because the skeleton has no datasource configuration.
`SPEC.md` §8 requires that test to be backed by Testcontainers PostgreSQL; wiring it (and the
Flyway migration) is the first implementation task. This is the single accepted baseline
failure and must be cleared before the first feature commit.

## Measured, not yet enforced

| Metric | Today | Direction |
|--------|-------|-----------|
| Project line coverage | Not measured — no JaCoCo configured and no API implementation yet | Record the baseline after the first implementation slice; must not fall |
| Dependency vulnerabilities | Not scanned — no scanner installed | Nothing high or above once a scanner is wired into CI |
| Task-end test suite duration | Skeleton only (~3 s) | Under 90 s locally after Testcontainers tests are added (CI has no local budget) |

## Planned gates (require Ask-first `pom.xml` / CI changes)

These defaults are agreed but not active until their tooling is installed and verified:

| Dimension | Rule | Command | Reason |
|-----------|------|---------|--------|
| Coverage | Changed lines ≥ 80% covered | JaCoCo Maven plugin + report | Forces a test for new logic without penalizing small config/boilerplate classes |
| Dependency security | No high or critical vulnerabilities | `osv-scanner scan source -r .` in CI | External opinion; agent-written tests cannot judge dependency risk |
| Secrets | No findings | `gitleaks dir . --redact --no-banner` in CI | External scanner catches credentials that pattern checks miss |
| Test suite | Task-end tests under 90 s locally | `./mvnw test` | Longer than that and the check stops being run |

Rules for activating a planned gate: install the tool, run its command against a deliberate
violation and a clean control, confirm the violation fails and the control passes, then move
the row into "Enforced with numbers". Coverage is measured from the report the suite already
produces; do not run the suite twice.

## Exceptions

| ID | Rule | Path | Reason | Owner | Expires |
|----|------|------|--------|-------|---------|
| — | — | — | No exceptions | — | — |
