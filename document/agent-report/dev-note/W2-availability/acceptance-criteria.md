# Acceptance Criteria — QA disposition

[Index](../W2-availability.md) · [Plan AC](../../dev-plan/W2-availability/acceptance-criteria.md) · [Detailed results](test-plan-report.md)

| AC | Result | Evidence summary |
|---|---|---|
| AC01 | PASS | R01–R04, R07–R09, R13. Browser POST/PATCH/DELETE replay, refresh outcomes and data after route remount. Earlier QA covers week/date scope and grid totals. |
| AC02 | PASS | R10 preserves 00:00 and 24:00 in the form. Current Java and frontend suites cover input bounds and validation. |
| AC03 | PASS | Current Java interval and API suites plus Vue grid tests. Earlier real API/browser checks cover totals and overlap arithmetic. |
| AC04 | PASS | R05–R06, R10–R11. Browser reopened the conflict after a real 409 and required explicit confirmation. View tests cover revised fingerprint, cancel/revise, and remount. |
| AC05 | PASS | R10–R11. Quick Mark revision restores date, recurrence and full-day boundaries as a create draft. Browser verifies the unrelated edit survives and no write occurs before submission. |
| AC06 | PASS | R12. Browser switches account while recovery is pending. Store rejects late retry state across accounts. Current Java API suite covers owner isolation. |
| AC07 | PASS | R04, R06–R09, R13. Browser and MySQL confirm one version increment and one receipt per POST, PATCH and DELETE. Java integration reran concurrency and rollback checks. |
| AC08 | PASS | Fresh MySQL schema reached V4 with the rebuilt jar. Current backend gates passed. The earlier QA evidence supplies V3 upgrade and direct constraint checks. |
| AC09 | PASS | Browser validates the default W1 profile and receipt replay. Current backend and frontend suites cover sleep preference behavior. |

Pass means the noted tested cases passed; see per-scenario limits in the [report](test-plan-report.md). This is QA evidence, not a product-owner acceptance record.
