# EduMate backend

Java 21 modular monolith with Spring MVC, JPA, MySQL 8.4, Flyway and stateless JWT authentication.
Implementation contract: [BE boilerplate](../../../document/BE-boilerplate/BOILERPLATE.md).
Executed acceptance evidence and remaining deployment checks: [VERIFICATION.md](VERIFICATION.md).

The existing project versions are retained: Spring Boot **4.1.3**, Gradle **9.9.3** and Spring AI **2.0.3**.
The wrapper distribution has a pinned official SHA-256 checksum. Spring AI remains a dependency;
chat, embedding, image, moderation, audio speech and audio transcription selectors under
`spring.ai.model` are explicitly set to `none`. This disables inherited provider model defaults for
the baseline, which needs no OpenAI key. Enabling an AI feature requires explicit provider configuration.
The original starter package was normalized to `com.uit.se.doan2.edumate` to satisfy the boilerplate's
lowercase package rule. EduMate now includes student profiles, availability, courses, tasks,
planning, progress and explanations. See the [integrated demo](../../../README.md#demo)
and [W11 acceptance report](../../../document/agent-report/dev-note/W11-e2e-evaluation.md).

For a local demo with no model requests, set `PLANNING_PROVIDER=disabled` and
`PLANNING_STRATEGY=DETERMINISTIC` in the launching shell before starting Gradle.
The application default remains `WORKFLOW`. Use `REFRESH_COOKIE_SECURE=false` only
for local HTTP. The browser connects through Vite on port 5173.

## Local setup

Requirements: JDK 21, Docker Engine/Desktop running with Linux containers, and a free local MySQL port.
Run commands from this directory. Use a dedicated local database; migrations create schema and seed
the `USER` and `ADMIN` roles. Hibernate validates the schema on every startup; it does not update it.

Copy `.env.example` to `.env` and fill its blank secrets with independently generated values.
Generate a signing key with `openssl rand -base64 32` or the PowerShell command below.
Keep `.env` local and untracked. Configure `DB_NAME`, `DB_PORT` and `DB_URL` consistently if changed.
Compose reads `.env` for interpolation, but **does not export those variables into the JVM**.
Set the same values in the launching shell or IDE before running Gradle.

Linux/macOS (Bash):

```bash
cp .env.example .env
# Edit .env first. Only source a file you authored and trust; sourcing executes shell code.
# Use shell-compatible quoting for passwords containing shell metacharacters.
set -a
source ./.env
set +a
docker compose up -d --wait db
./gradlew bootRun
```

Windows (PowerShell 7):

```powershell
Copy-Item .env.example .env
# Edit .env first, then configure matching JVM values below.
$env:DB_URL = 'jdbc:mysql://127.0.0.1:3306/app_db'
$env:DB_USERNAME = 'app_user'
$env:DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'DB password from .env' -AsSecureString)).Password
$env:JWT_SECRET_BASE64 = [Net.NetworkCredential]::new('', (Read-Host 'JWT key from .env' -AsSecureString)).Password
docker compose up -d --wait db
.\gradlew.bat bootRun
```

To generate a key in PowerShell 7 before filling `.env`:

```powershell
[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```

Optional JVM variables are listed in `.env.example`, including exact CORS origins, port, issuer,
audience and token lifetime. Export any overrides as well. Database credentials must be nonblank;
the signing key must decode to at least 32 bytes. Defaults are port `8080`, issuer `EduMate`, audience
`edumate-api`, lifetime 15 minutes and no allowed browser origins. Wildcard CORS origins are rejected.

`GET http://localhost:8080/actuator/health` should return `{"status":"UP"}` when the application and
database are healthy. Health is the only exposed actuator endpoint. Use `docker compose stop db` to
stop the local database without deleting its volume. Recreating or deleting a volume removes data.

## Provision the initial administrator

Stop the web application and run the separate `admin-bootstrap` profile with the normal DB and JWT
environment still configured. This process applies migrations, runs without a web listener and closes
the application context afterward. Inject credentials temporarily; do not store them in `.env`, command
arguments, tracked files or shell scripts.

PowerShell:

```powershell
$env:BOOTSTRAP_ADMIN_USERNAME = Read-Host 'Admin username'
$env:BOOTSTRAP_ADMIN_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Admin password' -AsSecureString)).Password
try {
    .\gradlew.bat bootRun --args='--spring.profiles.active=admin-bootstrap'
    $bootstrapExit = $LASTEXITCODE
} finally {
    Remove-Item Env:BOOTSTRAP_ADMIN_USERNAME, Env:BOOTSTRAP_ADMIN_PASSWORD -ErrorAction SilentlyContinue
}
# Inspect $bootstrapExit: zero means success; nonzero requires inspection before retry.
```

Bash:

```bash
read -r -p 'Admin username: ' BOOTSTRAP_ADMIN_USERNAME
read -r -s -p 'Admin password: ' BOOTSTRAP_ADMIN_PASSWORD
printf '\n'
export BOOTSTRAP_ADMIN_USERNAME BOOTSTRAP_ADMIN_PASSWORD
./gradlew bootRun --args='--spring.profiles.active=admin-bootstrap'
bootstrap_exit=$?
unset BOOTSTRAP_ADMIN_USERNAME BOOTSTRAP_ADMIN_PASSWORD
# Inspect $bootstrap_exit before retry.
```

Usernames are trimmed, lowercased ASCII with 3–50 characters (`[a-z0-9][a-z0-9._-]{2,49}`). New passwords
need at least 12 characters and at most 72 UTF-8 bytes. Bootstrap creates an account with ADMIN only.
Rerunning for an existing ADMIN preserves its password/status; collision with an existing USER fails
without elevation. Normal startup never provisions an admin, even if bootstrap variables are present.

## API and security behavior

JSON success responses are direct DTOs; errors contain `code`, `message`, `requestId` and `fieldErrors`.
Every request receives a new server-generated `X-Request-Id`. Auth responses use `Cache-Control: no-store`.

| Method and path | Access | Success |
|---|---|---|
| `POST /api/v1/auth/register` | Public | 201 user |
| `POST /api/v1/auth/login` | Public | 200 access token, session ID and user, plus refresh cookie |
| `POST /api/v1/auth/refresh` | Refresh cookie and `X-Edumate-Session` | 200 new access token and rotated cookie |
| `GET /api/v1/auth/account` | Authenticated | 200 own user |
| `POST /api/v1/auth/logout` | Bearer token or refresh cookie with `X-Edumate-Session` | 204 empty |
| `GET /api/v1/users?page=0&size=20` | ADMIN | 200 page |
| `GET /api/v1/users/{id}` | ADMIN | 200 user |
| `PATCH /api/v1/users/{id}/status` | ADMIN | 200 user |

Registration body: `{"username":"demo_user","password":"<your-password>","confirmPassword":"<same-password>"}`.
Login body: `{"username":"demo_user","password":"<your-password>"}`.
Status body: `{"enabled":false}`. Unknown JSON fields are rejected, including registration roles/status.
Registration grants USER only. Pages are zero-based, size 1–100, ordered by ID ascending.

Send protected requests with `Authorization: Bearer <accessToken>`. Omit the bearer header when logging
in/registering: supplying an invalid token can cause rejection even on a public endpoint. Passwords are
BCrypt-hashed. JWTs use HS256 with issuer/audience and required-claim validation, at most 30 seconds
clock skew. Persisted status, roles and token version are checked on each bearer
request. Token claims never grant roles. Logout revokes **all sessions** for the current account.
Disabling or re-enabling a user invalidates old tokens; admins cannot change any ADMIN account's status.
An already authorized in-flight request cannot be retroactively canceled by logout/disable.

The refresh token is delivered in a host-only `HttpOnly`, `Secure`, `SameSite=Strict` cookie at
`/api/v1/auth`. Refresh and cookie-based logout require the matching session ID in `X-Edumate-Session`
and omit the bearer header. The server stores a digest of each token. Every successful refresh rotates
the token and preserves the original session expiration. Reuse of a rotated, still-valid token revokes
the account's sessions. `REFRESH_TOKEN_TTL` defaults to `P7D`. For local HTTP environments where the
browser rejects Secure cookies, set `REFRESH_COOKIE_SECURE=false` in the local backend process.

### Upgrading a database missing V7.1

Fresh databases and databases that already applied V7.1 use the default Flyway settings. For an
existing database at V8 or V9 without V7.1, use the following controlled maintenance procedure:

1. Stop all backend instances and scheduled workers. Confirm the effective application and Flyway
   datasource points to the intended database, including any environment, profile or deployment
   overrides of `DB_URL` and Flyway connection settings. Take a restorable backup and inspect
   `flyway_schema_history` against the migration files: verify V8 or V9 succeeded, version `7.1` is
   absent, and it is the only missing earlier migration. Investigate any failed migration or other
   gap before continuing; out-of-order applies to all eligible migrations for that launch.
2. Start one backend instance with its normal configuration plus the temporary environment variable
   `SPRING_FLYWAY_OUT_OF_ORDER=true`. Keep Flyway validation enabled. Do not change migration files
   or edit schema history. If startup or validation fails, stop and investigate; do not repair or
   retry blindly.
3. Confirm startup succeeds and `flyway_schema_history` shows successful version `7.1` and all later
   migrations, including the latest available version. Check application health and representative
   existing data and authentication flows.
4. Stop that instance, remove `SPRING_FLYWAY_OUT_OF_ORDER` from the process and deployment
   configuration, then restart normally. Confirm startup and health before restoring other instances.

Serve the frontend and API on the same origin in production. With separate same-site origins, list the
frontend origin in `CORS_ALLOWED_ORIGINS`. Credentialed CORS is enabled on login, refresh and logout.
Production deployments must provide HTTPS, DB TLS, external secret/key management, auth rate limits,
body-size limits, safe access logging and administrative audit controls.

## Verification

Tests require a fresh, isolated real MySQL 8.4 database on `localhost` or `127.0.0.1`, named exactly
`app_test` or `edumate_test`. They reject other URLs and mutate fixture data. Never point them at a
shared development or production database. H2 is not an acceptance substitute.

One way to provision a separate test container is to export temporary `MYSQL_ROOT_PASSWORD`,
`DB_USERNAME`, `DB_PASSWORD` and `JWT_SECRET_BASE64`, then run:

```bash
docker run --detach --name edumate-test-db --publish 127.0.0.1:3307:3306 \
  --env MYSQL_DATABASE=app_test --env MYSQL_ROOT_PASSWORD \
  --env MYSQL_USER="$DB_USERNAME" --env MYSQL_PASSWORD="$DB_PASSWORD" mysql:8.4
# Wait for MySQL readiness before running tests.
export DB_URL='jdbc:mysql://127.0.0.1:3307/app_test'
./gradlew clean check
./gradlew bootJar
```

On PowerShell, use `docker run` on one line (replace shell variable syntax with `$env:...`), set
`$env:DB_URL = 'jdbc:mysql://127.0.0.1:3307/app_test'` and replace `./gradlew` with `.\gradlew.bat`.
Use different test credentials/key from the application. The GitHub Actions workflow provisions its
own isolated MySQL service and uploads reports even on failure.

Focused commands:

```bash
./gradlew checkstyleMain checkstyleTest
./gradlew pmdMain pmdTest
./gradlew test jacocoTestReport
```

Reports are in `build/reports/checkstyle/`, `build/reports/pmd/`, `build/reports/tests/test/` and
`build/reports/jacoco/test/`. `check` includes main/test quality checks, tests and JaCoCo reporting.
Passing acceptance requires executed evidence for all gates in boilerplate 09; this README alone
does not establish a passing build, runtime smoke test or CI result.

## Extension points

Add business features as sibling packages with their own entity, DTO, repository, service and controller.
Keep controllers thin, map DTOs inside service transactions, use constructor injection, and add additive
Flyway migrations. Keep database account locking for token-version changes and service authorization.
Consult the [API contract](../../../document/approved-application-docs/system-design/04-api-contract.md)
and [planning design](../../../document/approved-application-docs/system-design/05-agent-architecture.md)
before changing an existing flow.
