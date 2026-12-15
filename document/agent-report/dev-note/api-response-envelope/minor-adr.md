# Minor ADR and Blockers

## API-ENV-01 — approved contract conflict

**Status:** RESOLVED 2026-12-15. Source: user message `API-ENV-01: conflict thì sửa theo quy tắc mới`. The approved API contract was amended. See [plan decision record](../../dev-plan/api-response-envelope/minor-adr.md).

## Verification blockers

- Backend full test run has 60/142 context-init failures.
- Backend `check` failed Checkstyle; post-fix retest is pending.
- Exact focused-test command and durable logs were not included in the handoff.
- FE suite/build, complete HTTP/security/CORS/error matrix, and actual authenticated task edit remain unverified.

