# Acceptance Criteria — QA disposition

[Index](../W2-availability.md) · [Plan AC](../../dev-plan/W2-availability/acceptance-criteria.md) · [Detailed results](test-plan-report.md)

| AC | Result | Evidence summary |
|---|---|---|
| AC01 | PASS | CRUD, reload, week/date scope, grid and totals exercised in browser/API. |
| AC02 | PASS | Invalid boundaries and malformed payloads rejected; full-day/24:00 boundaries exercised. |
| AC03 | PASS | Sleep/busy unions and totals checked in API/browser, including overlap arithmetic. |
| AC04 | PASS | Conflict cancel/confirm and overlap replay tested; same block excluded from self-conflict. |
| AC05 | PASS | Whole-day and exact 00–12/12–24 quick marks verified; labels clarify the ranges. |
| AC06 | PASS | Owner isolation, unauthorized access, account switch and stale-tab behavior exercised. |
| AC07 | PASS | Version/idempotency, concurrency, rollback suite, audit snapshot immutability verified across test and API layers. |
| AC08 | PASS | Blank and populated V3 migrations, all targeted DB constraints (9 direct rejection cases), and repository query boundary reviewed. |
| AC09 | PASS | Defaults, partial PATCH, validation, persistence after relogin and recalculation verified. |

Pass means the noted tested cases passed; see per-scenario limits in the [report](test-plan-report.md). This is QA evidence, not a product-owner acceptance record.
