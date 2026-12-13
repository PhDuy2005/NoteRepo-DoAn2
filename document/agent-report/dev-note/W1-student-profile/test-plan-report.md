# W1 — Test Plan/Report (dev-note)

## Test Plan

Kế hoạch kiểm thử chính thức nằm trong [W1 dev-plan Test Plan](../../dev-plan/W1-student-profile/test-plan-report.md). Các backend checks sau repository refactor đã chạy PASS theo bảng bên dưới. Với thay đổi backend tiếp theo, chạy `.\gradlew.bat --no-daemon clean check bootJar` trên isolated MySQL và xác minh profile replay, owner lock/version conflict, schema migration. Không dùng browser/API evidence pre-refactor để khẳng định E2E post-refactor.

## Test Report

### Current architecture review

| Check | Status | Evidence |
|---|---|---|
| Service DB access boundary | PASS (static review) | Coordinator scan: `ProfileService` injects `StudentProfileRepository`/`CommandReceiptRepository`; query methods are in repository interfaces. |
| Backend/MySQL after repository refactor | PASS | Luna confirmed PowerShell `.\gradlew.bat --no-daemon clean check bootJar` PASS on isolated MySQL 8.0.45 V3. XML: 98 total, 42 integration, 0 failed/skipped/errors; Checkstyle, PMD, JaCoCo, schema validation, and `bootJar` pass. Includes profile bounds, concurrent POST (201/409), PATCH pessimistic lock/version (200/409), ownership, idempotency replay/hash-conflict tests. Jar contains repository interfaces; service has no SQL/JDBC. Current green archive `%TEMP%\edumate-w1-jpa-full-check-green-20261214`. |
| V2→V3 legacy smoke after refactor | PASS | Luna used isolated schema `edumate_upgrade_jpa_final` on loopback 33317. Started jar with Flyway target 2 and `SPRING_JPA_HIBERNATE_DDL_AUTO=none` only to register legacy user (one row; no profile table), removed overrides, then started final jar with normal schema validation. Boot UP, V3 with three migrations, legacy login, GET `404 PROFILE_REQUIRED`, POST `201`, GET readback and one profile row all verified. |

### Historical outcomes before repository refactor

These results were produced against the earlier implementation where `ProfileService` queried through `JdbcTemplate`. They are useful history, but do not validate backend behavior after refactor.

| Area | Historical status | Evidence |
|---|---|---|
| Backend full suite | PASS (pre-refactor) | Luna: `.\gradlew.bat --no-daemon clean check bootJar`; XML had 98 passed (42 integration), zero errors/failures/skips; Checkstyle, PMD, JaCoCo, `bootJar` PASS. Archive `%TEMP%\edumate-w1-full-check-green-20261214`. |
| V2→V3 upgrade | PASS (pre-refactor) | Luna: isolated schema `edumate_upgrade_w1` on loopback 33317; boot target 2, register legacy account, reboot with normal Flyway, verify V3, legacy login, GET `404 PROFILE_REQUIRED`, POST `201`, GET round-trip. |
| W0 override-negative guard | PASS (historical targeted run) | Luna: targeted `BackendIntegrationTests.migrationsSeedRolesAndRegistrationStoresOnlyHash` on isolated MySQL server `127.0.0.1:33318`, `DB_URL`→`edumate_test`, Spring datasource override→`app_test`; expected abort in `@BeforeEach`; seeded user and role each remained count 1. This intentional test failure proves guard before cleanup. Archive `%TEMP%\edumate-w0-override-negative-20261214`; independent of the repository-interface refactor. |
| FE automated checks | PASS | Terra: `npm.cmd ci` (before App.vue fix), then type-check, tests (15 files/54 tests including AppShell integration), build PASS after mount fix. `npm audit` reported 10 advisories (8 moderate, 2 critical); lockfile unchanged. |
| Browser/API core flow | PASS | Terra: `node (Join-Path $env:TEMP 'edumate-w1-browser\run.cjs')`, Chrome 158.0.8127.108. Synthetic users registered through auth API; profile create, reload, update, logout/login; two-tab stale conflict retained draft; A/B isolation; simulated network abort feedback. Direct unauthenticated `/profile` redirected to `/login?redirect=/profile`. Screenshot `%TEMP%\edumate-w1-browser\stale-conflict.png`. |
| Browser validation | PASS | Set target to 29, submit emitted zero POST requests; reload confirmed no profile/persisted change. |
| Late account response | NOT VERIFIED end-to-end | FE unit test covers it. Browser held A GET with `route.fetch`, switched page to B, then navigation aborted A response before the app consumed it; B remained intact. |

### Current acceptance status

Backend/MySQL rerun and V2→V3 legacy smoke after repository refactor PASS. User acceptance of W1 implementation remains **PENDING** review. Browser/API evidence predates the repository refactor; FE unit tests and browser flows passed on that earlier runtime snapshot. Do not reuse historical browser evidence as post-refactor verification.
