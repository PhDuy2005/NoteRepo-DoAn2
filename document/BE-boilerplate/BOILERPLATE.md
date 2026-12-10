# Java Backend Boilerplate — Agent entry point

Version 1.0 | Language: Java 21 | Architecture: modular monolith, layered by feature

This directory is a self-contained **implementation specification**, not an already compiled application. Give an implementation agent this file **and every linked file**. It must generate a runnable Spring Boot backend, not merely reproduce the documentation. The baseline contains a real `user` module, authentication and authorization, migrations, API conventions, quality gates and tests. No dependency on the original Java-CoBan repository is required.

## 1. Inputs and defaults

| Input | Default | Rule |
|---|---|---|
| `PROJECT_NAME` | `backend` | Gradle root project and service name |
| `BASE_PACKAGE` | `com.example.backend` | lowercase, dot-separated valid Java identifiers; replace in every Java package/import and directory path |
| `DB_NAME` | `app_db` | SQL identifier, not a password |
| `API_PREFIX` | `/api/v1` | change consistently in contracts, tests, security and docs only when requested |
| `JWT_ISSUER` | `backend` | unique per application/environment |
| `JWT_AUDIENCE` | `backend-api` | unique per API/environment |
| `BOOT_VERSION` | `4.0.7` | pinned reference baseline; verify security support and dependency resolution before generating a new project |
| `GRADLE_VERSION` | `9.5.1` | wrapper pinned; Java toolchain 21 |

Environment-specific passwords, signing keys and admin credentials are **not** inputs to commit. If no project parameters are given use the defaults; do not invent domain requirements. If a supplied existing project differs, preserve its conventions unless explicitly authorized to migrate and report conflicts before changing contracts.

## 2. Read order and work packages

| Stage | Specification | Deliverables / acceptance |
|---|---|---|
| A | [01 — Project setup](01-project-setup.md) and [.env.example](.env.example) | Gradle wrapper, dependencies, application configuration, local MySQL, README |
| A | [02 — Architecture & conventions](02-architecture-conventions.md) | canonical tree, layer rules, naming, example extension |
| A | [03 — Common & API contract](03-common-api.md) | error envelope, validation, pagination, trace ID |
| B | [04 — User domain & persistence](04-user-domain.md) | entities, repositories, Flyway, default roles |
| B | [05 — User service & REST API](05-user-api.md) | request/response DTOs, registration, account, admin management |
| C | [06 — Authentication & authorization](06-security.md) | BCrypt, signed JWT, live RBAC, token revocation, bootstrap, error behavior |
| A/D | [07 — PMD & Checkstyle](07-code-quality.md) | complete example Gradle configuration and rule XML, CI quality gate |
| D | [08 — Tests & CI](08-tests-ci.md) | unit + integration tests, real database, negative security matrix |
| E | [09 — Agent execution & acceptance](09-agent-handoff.md) | dependency order, parallel work ownership, final verification report |
| Reference | [10 — Provenance & decisions](10-reference-decisions.md) | what was retained and changed from Java-CoBan |

All links are mandatory except explicitly marked optional extensions. Read 01–06 **before** implementing any cross-module interface. The API table in 05, security rules in 06 and SQL in 04 are authoritative. If the examples conflict with the normative contracts, fix the examples rather than weakening the contracts. Source fragments explicitly marked as such require imports, annotations or surrounding code to be completed by the implementation agent.

## 3. Non-negotiable baseline

- Feature-first packages; within features use entity, DTO, repository, service, controller. Controller -> service -> repository; entities do not depend on transport or security.
- Backend only, single deployable application, MySQL + Flyway, `ddl-auto=validate`, constructor injection, DTOs at the HTTP boundary. Lombok is configured for main and test sources; use it within the rules in 02.
- Public registration always grants USER only. ADMIN endpoints are denied unless the current persisted account has ADMIN; user status and token version are checked on each bearer request. JWT access-only (15 minutes), no refresh token in v1. Logout revokes all tokens for the current account. No handmade JWT parser.
- No secret defaults in committed code, no wildcard credentialed CORS, no password/token in logs or returned user DTO, no hard-coded admin account.
- Both production and test source must pass Checkstyle and PMD, with explicit rule-specific and justified exceptions only. Tests must exercise actual security filter chain and real MySQL migrations.

## 4. Copy/paste prompt for an implementation agent

> Read `boilerplate/BOILERPLATE.md` and every linked Markdown file in order. Use the default parameters unless I provide overrides. Generate the complete Java 21 / Spring Boot backend into the target repository following the canonical tree and API/security contracts. Do not copy education-domain code. Implement all mandatory features, SQL migrations, Gradle wrapper, local Docker Compose, PMD, Checkstyle, tests, CI and README. If parallel agents are available, follow the ownership/dependency rules in 09. Do not silently relax security or quality gates to make tests pass. Run the commands in 08 and report actual exit codes, evidence, and any unverified requirement. Stop before claiming completion if a required gate is blocked; provide reproduction commands and the outstanding work. Do not deploy or push without explicit authorization.

## 5. Completion definition

A new clone can start with documented environment variables and MySQL, apply migrations, provision one administrator through a controlled one-off process, register and log in a normal user, use the account endpoint, correctly deny an unauthorized admin request, revoke tokens, and run `./gradlew clean check` with zero violations and passing tests. See the complete checklist in 09. No requirement is satisfied solely by writing a Markdown description.
