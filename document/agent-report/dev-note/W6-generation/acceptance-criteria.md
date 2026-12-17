# Acceptance Criteria

[Index](../W6-generation.md); [planned criteria](../../dev-plan/W6-generation/acceptance-criteria.md); [final report](test-plan-report.md#final-verification---2026-12-17).

| ID | Status | Verified evidence |
|---|---|---|
| AC01 | PASS | Strict schema/alias/privacy and three-role HTTP tests; real canaries/corpora and canonical persisted AI. AI attribution requires all roles and exact validation |
| AC02 | PASS | Durable MySQL claims/lease/recovery; same-row CAS/exactly-one publication; committed input edit and expired lease rejection; real stalled HTTP socket deadline. Historical JVM recovery supplements final-source tests |
| AC03 | PASS | Final worker/validator/fault tests and canonical fresh AI/fallback; active changes only through explicit Apply |
| AC04 | PASS | Transactional Apply/discard/stale/replay/empty checks; canonical HTTP matrix/browser Apply and persisted active pointer |
| AC05 | PASS | Two-week rollback/history/pin/ongoing/replay tests, both forced edit/archive lock orderings, canonical confirmation and matching receipt/state |
| AC06 | PASS | 210 FE tests, type-check/build; coordinator review and real canonical Generate/review/Apply/archive; component/API coverage for empty/stale/errors/late responses |
| AC07 | PASS | Owner 401/foreign 404, envelope/status/If-Match, Location/no-store, replay and raw empty 204; bounded queue 429/Retry-After evidence and handler tests |
| AC08 | PASS | Provider normal/overload/failure samples for both providers, canonical terminal/UI timings, versions/config/hash and persisted provenance. Small samples are exploratory, not broad NFR proof |

Release Gate B: **PASS for W6 local scope**. No product AC is waived. Coverage combines unit, integration, source, HTTP and browser evidence at their stated scopes. W8 pin/check-in HTTP creation is unavailable; guarded integration fixtures verify those archive invariants. See the report for exact skips, fault-injection strategy and measurement limits.
