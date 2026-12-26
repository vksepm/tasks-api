# Constraints

Last reviewed: 2026-12-25 by owner (thresholds confirmed by owner: SpotBugs Medium
and above, OWASP dependency-check CVSS ≥ 7.0; all six numbered dimensions are wired
in `pom.xml` and five were verified with a deliberate violation and a clean control
on 2026-12-25; the first online NVD sync needs `NVD_API_KEY`)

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
  without an explanatory comment, no `// spotless:off` / `// spotless:on` spans, no compiler-plugin
  changes that hide errors, and no weakening of error handling.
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

| # | Dimension | Rule | Checked by | Runs at | Why this number |
|---|-----------|------|-----------|---------|-----------------|
| D1 | Compilation | Zero compiler errors at `--release 21` | `./mvnw -q compile` | every edit / task end | A compiling build is minimum evidence; `--release 21` keeps Java 22+ syntax/APIs out of code compiled by the installed JDK 25 (`SPEC.md` §2). |
| D2 | Format | Zero Spotless violations against Eclipse JDT formatting with the project's tab style | `./mvnw spotless:check` (`./mvnw spotless:apply` fixes) | every edit / task end | Formatting is mechanical, so any violation is a failure, not a warning; clean diffs keep review signal. |
| D3 | Static analysis | Zero SpotBugs findings at Medium or High priority (`<threshold>Default</threshold>` maps to SpotBugs `-medium`; `effort=Max`) | `./mvnw compile spotbugs:check` | task end, CI | Owner chose Medium+; Low-priority style warnings get blocking gates disabled. `compile` is part of the command because `spotbugs:check` alone skips analysis with no compiled classes. |
| D4 | Coverage | Changed lines ≥ 80% covered | JaCoCo XML written by `./mvnw test`, read by `python3 scripts/check-changed-coverage.py --base main` | task end, CI | High enough to force a test for new logic, low enough to allow a config line; scoped to changed lines so legacy debt does not block new work. Reads the existing report; no second test run. |
| D5 | Security: dependencies | Zero dependency vulnerabilities with CVSS ≥ 7.0 (High or Critical) | `./mvnw org.owasp:dependency-check-maven:check` (`failBuildOnCVSS=7`) | CI | Owner chose High/Critical; below 7.0 is mostly noise for this project's risk. External vulnerability database, not self-judged. |
| D6 | Architecture | Zero cycles in the package dependency graph | ArchUnit `ArchitectureTest` run by `./mvnw test` (or `./mvnw test -Dtest=ArchitectureTest`) | task end, CI | Any cycle is a failure; direction stays controller → service → repository → entity (`SPEC.md` §6). |

These commands were verified on 2026-12-25: clean controls pass, deliberate violations fail
(formatting, SpotBugs finding, uncovered changed lines, package cycle), and the changed-line
checker exits `2` rather than passing when its report or git base is missing. Dependency-check
fails the build on a scanner/NVD update error, and runs cleanly against cached data with
`-DautoUpdate=false`; the first online NVD sync was rate-limited (HTTP 429) without an
`NVD_API_KEY`, so set `NVD_API_KEY` in CI and re-run to confirm a real vulnerability fails at
CVSS ≥ 7.0. `SONATYPE_OSS_INDEX_TOKEN` (a Sonatype Guide PAT) enables the optional supplemental
OSS Index analyzer; without it that analyzer logs a warning and is disabled while NVD still runs.

## Contract checks

| Check | Rule | Checked by | Runs at |
|-------|------|-----------|---------|
| Tests | 0 failures, 0 errors, 0 skipped | `./mvnw test` (requires Docker) | task end, CI |
| Disabled tests | 0 matches in test sources | `! grep -rnE '@Disabled|@Ignore|Assumptions\.' src/test/java` | review, CI |
| Test-skip flags | 0 matches in `pom.xml` | `! grep -nE 'skipTests|maven\.test\.skip' pom.xml` | review, CI |
| API contract coverage | 100% of the endpoint/status rows in `SPEC.md` §5.4 have an automated test | `python3 scripts/check-contract-coverage.py` plus `./mvnw test` | review, CI |

Why these numbers: every documented status code is a promised contract and a non-skipped
suite is the minimum evidence that a change works.

**Known baseline (2026-12-25):** `./mvnw test` currently fails only in the pre-existing
`TasksApiApplicationTests.contextLoads` because the skeleton has no datasource configuration.
`SPEC.md` §8 requires that test to be backed by Testcontainers PostgreSQL; wiring it (and the
Flyway migration) is the first implementation task. This is the single accepted baseline
failure and must be cleared before the first feature commit. `ArchitectureTest` passes on its
own (`./mvnw test -Dtest=ArchitectureTest`). Compilation, Spotless, and SpotBugs pass on the
clean tree.

## Other planned gates (require Ask-first CI changes)

| Dimension | Rule | Command | Reason |
|-----------|------|---------|--------|
| Secrets | No findings | `gitleaks dir . --redact --no-banner` in CI | External scanner catches credentials that pattern checks miss |
| Test suite | Task-end tests under 90 s locally | `./mvnw test` | Longer than that and the check stops being run |

## Measured, not yet enforced

| Metric | Today | Direction |
|--------|-------|-----------|
| Project line coverage | 95.3% line coverage (203/213 lines; JaCoCo `./mvnw test`, 2026-12-25) | Baseline must not fall |
| Dependency vulnerabilities | Scan with NVD + OSS Index on 2026-12-26 passed: 0 findings at CVSS ≥ 7.0 (Jackson 2.21.10/3.1.10 overrides fixed CVE-2026-142547/142546; one documented devtools CPE false-positive suppression; sub-7 findings remain, max 6.3 in logback) | Zero at CVSS ≥ 7.0 (D5); keep `NVD_API_KEY` and `SONATYPE_OSS_INDEX_TOKEN` in CI and re-scan |
| Task-end test suite duration | ~15 s locally (132 tests, Testcontainers PostgreSQL) | Under 90 s locally (CI has no local budget) |

## Exceptions

| ID | Rule | Path | Reason | Owner | Expires |
|----|------|------|--------|-------|---------|
| — | — | — | No exceptions | — | — |
