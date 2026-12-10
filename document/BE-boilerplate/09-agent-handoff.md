# 09 — Agent execution and acceptance checklist

[Entry point](BOILERPLATE.md) | [Provenance](10-reference-decisions.md)

## Orchestration

Use a coordinator and separate work packages where subagents are available. Sequential execution is equally valid. All agents receive BOILERPLATE.md and all specifications. First agree project inputs, SQL schema, DTO names, principal and error contracts. Never let multiple agents edit the same file simultaneously. Work in separate worktrees/branches if supported; integration owner alone merges. No remote push, PR, deployment or destructive DB action without explicit approval.

| Agent | Reads | Owns | Depends on |
|---|---|---|---|
| A — Foundation | 01,02,03,07 | root Gradle/config, compose, application, common classes, quality XML | agreed parameters |
| B — Persistence | 04,02 | user/domain/entity, repository, migration SQL | schema agreement |
| C — Security | 06,03,04,05 | security/, config/SecurityConfiguration, bootstrap mechanism | B repository contract; A common error contract |
| D — User API | 05,04,06 | user DTOs, controllers, UserService, AuthService | B entities/repository; C token/principal contract |
| E — Verification | 08,07 | tests/, CI workflow, reports | A–D integration; can draft tests earlier |
| Coordinator | all | README, decisions, integration, final acceptance | all |

C owns AdminBootstrapService and runner; D must not modify those. A owns build.gradle.kts; other agents request dependency additions through A. Freeze interfaces before C/D parallel code: `JwtTokenService.issue(Long,long)`, `expiresIn()`, `CurrentUser(Long,String,long)`, `UserRepository.findWithRolesById(Long)`, `findByIdForUpdate(Long)`, `UserService.toResponse(User)`, `AppException` and error shape. No circular dependencies. Shared changes coordinated, not duplicated. Merge A + B then C/D then E; run compilation after each merge. An independent reviewer (or coordinator when unavailable) inspects security and architectural boundary violations before final acceptance.

Each agent reports: created/modified files, interface decisions, tests run and exact exit codes, unresolved blockers, requested changes outside ownership. No fabricated test evidence.

## Acceptance matrix

| Gate | Required evidence | Result |
|---|---|---|
| G1 bootstrap | wrapper --version, Java 21; clean clone build instructions | PENDING |
| G2 persistence | real MySQL fresh migration + restart, seed roles and schema validation | PENDING |
| G3 API | all 7 endpoints as specified; direct DTOs, stable status/errors | PENDING |
| G4 security | all A/Z/B cases in 08, no token/hash logging, admin bootstrap controlled | PENDING |
| G5 architecture | canonical tree, constructor injection, no entity HTTP serialization, no circular dependency | PENDING |
| G6 code quality | Checkstyle main/test, PMD main/test, negative probes removed | PENDING |
| G7 tests | test report, JaCoCo, real MySQL, CI job config | PENDING |
| G8 smoke | bootJar, bootRun, health, register/login/account/admin deny/logout | PENDING |
| G9 handoff | README, .env.example, no committed secrets, assumptions and limitations | PENDING |

Checklist is an unexecuted template. Change status to PASS/FAIL/NOT VERIFIED only after evidence. A missing required gate prevents claiming full completion. Do not change the security contract merely to pass CI.

## Final handoff format

```text
Project / branch / commit:
Parameters and resolved versions:
Files added or changed:
Design deviations and reasons:
Commands and exact exit codes:
Acceptance matrix (G1–G9):
Test counts and report locations:
Security limitations and deployment controls still required:
How to reproduce from a fresh clone:
Remaining work and blockers:
```

Document local/admin setup, API examples, security semantics (all-session logout, no refresh), quality commands, running real MySQL tests, secret handling and extension points. Never include actual JWTs, passwords or private repository contents in reports. Treat the specs as versioned engineering assets; changes to a shared contract require updating the entry point, affected docs and tests together.
