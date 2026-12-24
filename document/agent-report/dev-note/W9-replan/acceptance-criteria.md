# W9 Acceptance Criteria: implementation evidence

[Index](../W9-replan.md) | [Approved AC](../../dev-plan/W9-replan/acceptance-criteria.md) | [Test report](test-plan-report.md)

Status is PENDING where a named approved condition remains unverified. Evidence refers to the focused results and limits in the test report; a passing full backend gate does not independently close an AC.

## Review findings F01-F04

The focused checks and their limits are recorded in the [review findings test report](test-plan-report.md#review-findings-f01-f04). The original implementation audit follows below.

| AC | Evidence from this review round |
|---|---|
| AC01 · PASS | The opt-in migration and replay checks verified queue cutover, key replay before Active eligibility, the persisted receipt and terminal GET/SSE. The legacy replay check uses the same test with only the local database port adapted in a temporary copy. |
| AC02 · PASS | REPLAN eligibility and the check-in CTA continue to use the existing W9 entry points. The frontend gate includes the contextual CTA component regression. The original browser check-in evidence remains below. |
| AC03 · PASS | F01 tests distinguish the task/session ID collision from genuine pin conflicts, check daily-cap and spacing attribution, and exercise the old busy override followed by a changed conflicting interval. The original protected provenance and ledger checks remain below. |
| AC04 · PASS | The change reuses the existing identity matcher and revision diff. The original persisted exact/shifted/retasked and ambiguous tuple evidence remains below. |
| AC05 · PASS | Preflight terminal paths have no draft, signal acknowledgement or Apply receipt operation. The original concurrent Apply and restart evidence remains below. |
| AC06 · PASS | F01/F02 production worker tests publish only in the valid pin case, reject the destructive zero case and return NO_CAPACITY on a strict no-slot proof without starting a strategy. F04 tests cover terminal outcomes without a draft, the partial-capacity review path and the distinction from W6 PARTIAL. The browser reconnection check used intercepted API responses. The prior limitation of the defensive EMPTY_DRAFT path remains below. |
| AC07 · PASS | F03 tests cover a session starting, a week rolling over and a deadline expiring at beforeCommit, as well as claim replacement before terminal mutation. They confirm no new revision, outcome or warning from a losing claim. F04 tests reject terminal warnings belonging to another run or a week the user has left. |
| AC08 · PASS | F02 tests use the production hard-rule verifier while keeping the W7 short-break warning. F03 tests show that queue time reduces the shared 55 s compute window, incomplete search does not produce NO_CAPACITY, and W6 fallback remains available before the 60 s hard deadline. Repository methods own claim locking and terminal persistence. T01 verifies migration history and legacy replay. |

## Original implementation audit

| AC | Status | Strongest evidence and remaining named gaps |
|---|---|---|
| AC01 | PASS | T01 MockMvc covers default, explicit, key mode/week/owner, Active guards and V14 migrated replay; T02 covers queued GENERATE staling after Apply. MySQL `activeAfterCaptureBlocksGeneratePublishAndCrossModeLane` proves running GENERATE replay wins over changed eligibility, concurrent REPLAN is rejected by the shared lane, and publication after Apply becomes STALE/REPLAN_REQUIRED without replacing Active or adding a revision. |
| AC02 | PASS | T01 verifies manual current-week REPLAN without signals, previous/next/no Active guards and next-week GENERATE rejection. T06 browser proves contextual MISSED and PARTIALLY_COMPLETED CTA below threshold; component test verifies ineligible CTA hidden. Browser check-in after week closure is not an additional acceptance condition. |
| AC03 | PASS | T03/T08 MySQL preserves protected logical ID, task, times, pin, MANUAL source, JSON facts, non-null origin and ledger through REPLAN/Apply; T09 covers protected rows across four strategies. A matching persisted audit permits the old busy overlap; PATCH changing that interval yields PINNED_CONFLICT without publication or metadata change. |
| AC04 | PASS | Persisted/reloaded REPLAN diff covers exact, shifted, retasked and ambiguous legacy base tuples; exact chooses the smallest eligible ID and shifted/retasked become remove/add despite provider ID. Unit tests prove one-to-one consumption and past tuple exclusion; verifier rejects duplicate candidates. |
| AC05 | PASS | T05 verifies exact captured signal acknowledgement, replay and rollback, both ONE_OFF/Apply and check-in/Apply lock orders, and archive with a pending signal. T06 browser verifies two MISSED recommendation, CTA, Apply and reload; isolated JVM restart retains seeded acknowledgement and outstanding ONE_OFF with GET/SSE. T08 confirms REPLAN does not credit remaining or ledger. |
| AC06 | PASS | Worker/MySQL verifies no-op, destructive zero, partial capacity, no demand/capacity, PINNED_CONFLICT, stale, rescue/fallback and deadlines; W7 edit guard and confirmed empty archive are covered. A genuine empty WORKFLOW response uses verified fallback. Direct verifier/classifier test proves the defensive EMPTY_DRAFT guard and destructive precedence; an ordinary production run reaching that terminal has not been observed. |
| AC07 | PASS | T02 and T05 cover queued/publish freshness, clock rollover, new inputs, receipt replay and both check-in/ONE_OFF lock orders. MySQL changedProtectedMetadataRejectsApplyWithoutSideEffects blocks modified protected metadata; a ONE_OFF conflicting with a published future pin makes Apply return STALE_PLAN for both old and current input versions, without changing pointers, acknowledgement or receipt. |
| AC08 | PASS | T08 verifies other-week reservation, excluded archived/completed/overdue tasks, remaining and ledger through REPLAN/Apply, check-in and week close. PlanningEngineTest covers priority and deadline. T09 exercises four configured strategies, shared verifier, loopback rescue/fallback, transport interruption and budget/lease; T01 proves V14 to V15 upgrade and checksum. External provider canary is optional and separately skipped. |
