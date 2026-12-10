# 08 — Tests and CI

[Entry point](BOILERPLATE.md) | [Agent handoff](09-agent-handoff.md)

## Test strategy

JUnit 5, Spring Boot test, MockMvc, Spring Security test support, real MySQL 8.4 isolated database. Test credentials and signing keys are ephemeral and never shared with production. Use `@SpringBootTest` with full filter chain and `@AutoConfigureMockMvc` from the resolved Boot 4 test module. Use real bearer tokens from login in integration tests; mocked authentication alone cannot prove JWT validation. Tests must create their own users, isolate data, and not depend on execution order. Never point tests at an existing database. Clean tables in FK order between tests or use unique usernames; verify Flyway on a fresh empty DB in CI. Do not use transactional test rollback to hide transaction-commit defects. For simultaneous operations use distinct threads/connections and bounded timeouts.

| ID | Test | Expected |
|---|---|---|
| DB-01 | Empty MySQL startup and Flyway validation | V1/V2 applied, USER/ADMIN seeded; schema validates |
| U-01 | Register valid input | 201; normalized username; only USER; stored BCrypt hash; no hash in response |
| U-02 | Register with role/admin/status/unknown field | 400; no account created |
| U-03 | Duplicate username including case and concurrent duplicate | 409; exactly one row |
| U-04 | Short, mismatch, >72 UTF-8 bytes password | 400; no row |
| A-01 | Login valid credentials | 200; signed token with all claims, no credential/hash in response |
| A-02 | Wrong password, unknown username, disabled account | 401, equivalent error body except request ID |
| A-03 | GET account with valid real token | 200; correct current user |
| A-04 | Missing, malformed, tampered signature, wrong key/alg, unsigned token | 401; stable error format |
| A-05 | Expired beyond skew, future iat/nbf, wrong issuer/audience | 401 |
| A-06 | Missing or malformed exp/iat/jti/sub/ver | 401, never 500 |
| A-07 | Logout with two existing access tokens | 204; both tokens now 401; fresh login works |
| A-08 | Concurrent logout/status update | no lost token-version increment; revoked tokens stay invalid |
| Z-01 | USER tries list/detail/status admin endpoints, including own ID | 403; DB unchanged |
| Z-02 | ADMIN list/detail with pagination and status update | 200; valid stable page and correct target state |
| Z-03 | ADMIN disables USER then re-enables | existing bearer invalid after disable and re-enable; login denied while disabled |
| Z-04 | ADMIN tries disabling ADMIN (self or other) | 403; DB unchanged |
| Z-05 | Signed JWT containing forged role claim for normal user | 403 on admin route; persisted roles authoritative |
| Z-06 | DB role changes after token issue (test fixture) | old claim never overrides live role, or token invalidated when version changes |
| Z-07 | Role-protected service called through Spring proxy by USER | denied even without controller |
| B-01 | One-off bootstrap initial run, rerun, existing USER collision | admin created once; no silent elevation; password unchanged on rerun |
| B-02 | Normal startup with bootstrap env variables | no implicit admin provisioning |
| H-01 | Error mapping, invalid JSON, unknown route with valid token, wrong method | correct status + envelope, no stack trace |
| H-02 | Allowed/denied CORS preflight, no session cookie, no-store, request ID | policy and headers correct |
| Q-01 | PMD and Checkstyle main/test plus negative probes | fail on probe, pass after removal |

Unit tests cover normalization, password byte length, entity transitions, role authority mapping, token claim validation with fixed Clock, DTO mapping and error translation. Integration test status mutation and `@PreAuthorize` via real Spring proxy. Check for logs/serialization accidentally exposing sensitive values. Test admin bootstrap without web server, and fresh second startup migration idempotence. Use fixed clock or explicitly signed fixtures for expiration tests, not sleeping for 15 minutes.

## GitHub Actions skeleton

`.github/workflows/ci.yml` (local project names may vary; actions versions are example pins, verify supported versions and pin full commit SHAs in production):

```yaml
name: backend-ci
on: [push, pull_request]
permissions:
  contents: read
jobs:
  verify:
    runs-on: ubuntu-latest
    services:
      mysql:
        image: mysql:8.4
        env:
          MYSQL_ROOT_PASSWORD: ci-ephemeral-root
          MYSQL_DATABASE: app_test
          MYSQL_USER: ci_user
          MYSQL_PASSWORD: ci-ephemeral-password
        ports:
          - 3306:3306
        options: >-
          --health-cmd="mysqladmin ping -h localhost"
          --health-interval=5s --health-timeout=3s --health-retries=30
    env:
      DB_URL: jdbc:mysql://127.0.0.1:3306/app_test
      DB_USERNAME: ci_user
      DB_PASSWORD: ci-ephemeral-password
      JWT_ISSUER: backend-ci
      JWT_AUDIENCE: backend-ci-api
      SPRING_PROFILES_ACTIVE: test
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '21'
      - uses: gradle/actions/setup-gradle@v4
      - name: Generate ephemeral signing key
        run: echo "JWT_SECRET_BASE64=$(openssl rand -base64 32)" >> "$GITHUB_ENV"
      - name: Verify
        run: ./gradlew --no-daemon clean check
      - name: Reports
        if: always()
        uses: actions/upload-artifact@v4
        with:
          name: verification-reports
          path: build/reports/
          if-no-files-found: warn
```

The shown MySQL credentials are test-only isolated CI values. Do not reuse elsewhere. Restrict CI permissions, avoid `pull_request_target` for untrusted code, never pass production secrets. Set test profile to require isolated database and reject accidental prod URL. Ensure wrapper executable permission tracked. Configure branch protection to require `verify`. Test report upload is not a substitute for successful checks. Verify `./gradlew clean check` and `./gradlew bootJar` locally; include bootRun health and real HTTP smoke evidence in handoff. If dependencies, Docker, Java or network prevent execution, report NOT VERIFIED with actual error and remediation; don't mark tests passed based on source inspection.
