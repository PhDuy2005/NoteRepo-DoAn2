# Boilerplate implementation verification

Verified locally on 2026-12-11 (Asia/Bangkok). Branch `main`, starting commit `c447988`.
Implementation remains uncommitted; no push, PR or deployment was performed.

## Parameters and changes

- Target: `BE/EduMate/EduMate`; application name EduMate; package `com.uit.se.doan2.edumate`.
- Retained existing Java 21, Spring Boot 4.1.3, Gradle 9.9.3 and Spring AI 2.0.3 dependencies.
  Official distribution and wrapper JAR SHA-256 values were checked; distribution checksum is pinned.
- Normalized the original starter package and filesystem directories to lowercase for Checkstyle.
- Replaced the original one-line `application.properties` with `application.yml`, following the specification.
  All inherited AI model selectors default to `none`, allowing startup without an OpenAI key.
- Added common errors/request IDs/pagination, user persistence and DTOs, seven endpoints, live RBAC,
  JWT validation/revocation, one-off admin bootstrap, Flyway migrations, Compose and environment template.
- Added strict Checkstyle/PMD for both source sets, JaCoCo, five test classes, root GitHub Actions
  workflow `.github/workflows/backend-ci.yml`, setup/security documentation and this report.
- Hibernate's raw JDBC error logger is disabled because duplicate-key errors can contain usernames.
  Application unexpected-error logs contain request ID and exception type rather than exception bodies.

## Executed commands and outcomes

Commands below run from the project directory unless stated otherwise. Local test secrets were generated
for this run and kept only in ignored `.env.verification`; no credentials or tokens are included here.

| Command / check | Exit | Evidence |
|---|---:|---|
| `java -version` | 0 | Microsoft OpenJDK 21.0.12 |
| `gradlew.bat --version` | 0 | Gradle 9.9.3, Java 21 |
| Temporary wildcard-import/unused-field probes | 1 expected | Checkstyle AvoidStarImport and PMD UnusedPrivateField rejected probes; probes removed |
| `gradlew.bat clean check bootJar` | 0 | 95 tests, zero failures/errors/skips; all four quality tasks passed; JaCoCo and JAR generated |
| `docker compose --env-file .env.verification -p edumate-boilerplate-test up -d --wait db` | 0 | Dedicated MySQL 8.4 at local port 13306, `edumate_test` database |
| `docker compose --env-file .env.verification -p edumate-boilerplate-test restart db` | 0 | Restarted persisted database; subsequent startup validated schema/migrations |
| `java -jar build/libs/EduMate-0.0.1-SNAPSHOT.jar --spring.profiles.active=admin-bootstrap` | 0 / 0 / 1 expected | Initial admin creation, unchanged rerun, and USER collision respectively; no web listener |
| `gradlew.bat bootRun --args=--server.port=18081` | Started successfully | HTTP health 200/UP and all seven endpoints verified; temporary process stopped after smoke |
| Local HTTP/bootstrap smoke harness | 0 | `build/smoke-results.json`, `build/bootrun-smoke.log`, bootstrap logs |
| `git diff --check` | 0 | No whitespace errors |

Earlier verification attempts exposed inherited AI audio-model auto-configuration requiring credentials
and test-source PMD/import violations. These were fixed before the successful clean check.
The first HTTP harness incorrectly required health JSON to contain only `status`; Boot also includes
health groups. The harness was corrected to assert HTTP 200 and `status=UP`, then passed.

## Acceptance matrix

| Gate | Result | Evidence |
|---|---|---|
| G1 bootstrap | PASS | Genuine wrapper/checksums; Java 21; README setup instructions |
| G2 persistence | PASS | Fresh isolated MySQL Flyway V1/V2, role seeds, Hibernate validation, timestamp roundtrip and persisted restart |
| G3 API | PASS | Seven endpoints tested through real filter chain and HTTP smoke; DTOs/errors/pagination |
| G4 security | PASS | Negative signed/malformed JWT cases, live role/status/version checks, USER/admin denial, service proxy authorization, concurrent revocation, bootstrap creation/rerun/collision and normal-profile isolation |
| G5 architecture | PASS | Coordinator and security-agent source review: layered feature packages, constructor injection, safe DTO boundary and no bean cycle at runtime |
| G6 code quality | PASS | Checkstyle main/test and PMD main/test; negative probes rejected and removed; no blanket suppressions |
| G7 tests | PASS locally | 95 executed tests on real MySQL; JaCoCo generated; CI workflow configured. Remote CI NOT RUN |
| G8 smoke | PASS | bootJar, bootRun health UP, registration/login/account/admin denial/status/revocation/logout |
| G9 handoff | PASS | README, blank-secret environment template, ignored local secrets, assumptions and limitations documented |

## Test reports

| Suite | Executed | Failures / errors / skipped |
|---|---:|---|
| BackendIntegrationTests | 39 | 0 / 0 / 0 |
| JwtPropertiesTests | 16 | 0 / 0 / 0 |
| RequiredClaimsValidatorTests | 20 | 0 / 0 / 0 |
| BootstrapServiceTests | 5 | 0 / 0 / 0 |
| UserPolicyTests | 15 | 0 / 0 / 0 |

Reports: `build/reports/tests/test/index.html`, `build/reports/checkstyle/`, `build/reports/pmd/`,
`build/reports/jacoco/test/html/index.html`. JaCoCo recorded 373/405 covered lines and 164/197 branches;
there is no percentage gate. Standalone bootstrap process evidence is separate from JaCoCo.

## Reproduction and limits

Follow [README.md](README.md) to configure local environment and start MySQL. Tests fail closed unless
`DB_URL` identifies a local `app_test` or `edumate_test` database; they clear account tables and must
never target a shared database. Export the configured variables into the JVM environment before
`gradlew.bat clean check bootJar` (Linux: `./gradlew clean check bootJar`). Git tracks wrapper executable mode.

The verification application and dedicated MySQL container were stopped after smoke testing; the test
volume is retained. Reuse the ignored local environment file to restart that verification database.
No destructive database reset was performed. Local reports and smoke harness are ignored build artifacts.

Remote GitHub Actions execution and branch protection are NOT VERIFIED; they require publishing the
changes and repository administration. Production TLS, ingress rate limits/body limits, DB TLS,
secret rotation and deployment auditing remain deployment responsibilities described in README.
No frontend or additional application-domain features were implemented.
