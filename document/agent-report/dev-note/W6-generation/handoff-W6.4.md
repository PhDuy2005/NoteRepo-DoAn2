# W6.4 QA handoff

## Review remediation

Review baseline `a24343cf2710a44103e924852f5024064547a0f2`. Implementation commit `4497096` covers Critic failure and rescue (F01), validated candidate-bound feedback (F02), verifier-backed candidate summaries (F03), and normalized stop causes in terminal metadata or the allowlisted trace (F04). See the [remediation design](detail-design.md#review-remediation) and [test report](test-plan-report.md#w64-review-remediation) for source and execution evidence.

New Multi-Agent runs use `w6.4-multi-agent-v2` and `w6.4-pilot-v2`. Runs accepted with incompatible frozen contracts fail policy validation. The pilot parameters remain provisional. External provider capabilities remain **NOT VERIFIED**.

## Initial W6.4 QA checkpoint

The following records the local QA checkpoint preceding review remediation. The source and artifact timestamps refer to that checkpoint.

## Workspace

The shared worktree still contains uncommitted W6.4 production, tests, harness scripts, and dev-note edits from Terra and QA. QA-owned test files include `PlanningBudgetPlannerTest`, `MultiAgentPlanningStrategyTest`, `MultiAgentSequentialTest`, `MultiAgentToolIsolationTest`, `MultiAgentExecutorRejectionTest`, `MultiAgentProposalCeilingTest`, `MultiAgentSlotContentionTest`, `PlanningWorkerDeadlineTest`, `PlanningRunAcceptPolicyTest`, `PlanningWorkerIntegrationTest`, and `PlanningWorkerRaceIntegrationTest`. Generated `.gradle-user/` is cache, not a deliverable.

## Final evidence

- Full backend on isolated MySQL 8.4.13 with UTC, `W6_UPGRADE_DB_URL` unset: **374 tests, 0 failures, 0 errors, 9 skips**. Checkstyle main/test, PMD main/test and `bootJar` pass after AC08 trace fix. Final `clean check bootJar --continue --offline --no-daemon --console=plain` exited BUILD SUCCESSFUL in 3m15s. The jar timestamp is 2026-12-21 20:40:58.
- Complete post-fix full-suite XML snapshot: `.tmp/w64-final-8.4-ac08-xml/` (65 test class reports). The focused trace-fix run passed 93 tests / 0 failures / 1 canary skip (16 classes in the then-current Gradle report). The three legacy migration tests are skipped in the full suite by design because their catalog guards require an empty schema; W6.4's V9/V10 migration was separately run against empty port 13393 and passed 1/1.
- Migration was separately rerun with UTC against empty isolated MySQL 8.4.13 `app_test` on port 13393: **1 test, 0 failures, 0 skips**. Port 13392 already has tables and was not reset.
- Pre-trace-fix focused Multi-Agent/Single-Agent/budget/accept-policy/worker-deadline and DB worker-race suite: **118 tests, 0 failures, 1 canary skip**. Shared slot contention, mid-batch executor rejection, sequential and overlapping Planner/Critic paths, four proposal reservations, repeated concurrent idempotency replay via a MULTI_AGENT requester, Multi-Agent prompt/hash/rules/budget drift, profile/task/availability edits, and late publish after lease expiry are covered. After the AC08 change, the affected native focused suite passed 93 tests / 0 failures / 1 canary skip, and the final full 374-test gate passed.
- T7 has an actual worker/API fixture result: Critic HTTP 500 after a verified candidate produced PARTIAL, `DELEGATION_FAILED`, one candidate, run 2327/revision 537, and Apply. See the exact run summary in the test report.
- T3 overlap defect was in the test barrier: Planner decremented the latch twice, so two Planner handlers could release it before Critic arrived. The fixture now decrements once per handler and gates Planner repair turn 1 plus Critic. Three genuine reruns passed while retaining the actual transport span assertion. `.tmp/w64-overlap-spans.json` has sanitized role/start/end values showing Planner and Critic intervals overlap.
- FE gates pass: `npm.cmd test` (241 tests / 32 files), `npm.cmd run type-check`, and `npm.cmd run build`.
- T10 on MySQL 8.4.13: browser run 777 / revision 181 showed RUNNING before reload, reconnect for the same run, week switch, explicit Apply/reload, and logout/login as a second account in the same browser session. HTTP/SSE runs 778 SUCCESS/MULTI_AGENT, 779 PARTIAL/MULTI_AGENT, and 780 FALLBACK/DETERMINISTIC had receipt and SSE evidence. Jar used was built 19:06:30; production sources were stable before that build. Later final trace test uses jar 20:08:34 and was joined as run 2851/revision 699. Harness steps and environment are summarized in the W6.4 test report; no credentials are recorded.
- T9 pre-fix run 2850/revision 698 found zero `tool_call` trace events against receipt count 3; this red evidence remains under `.tmp/w64-ac08-summary.json` and `.tmp/w64-ac08-trace/`. After fix, run 2851/revision 699 matched provider/trace/receipt: 3 requests, model calls/spans 3, tool events 3 (2 Supervisor, 1 Planner), one delegation, tokens 24/9 and usageAvailable=true. Correlation DB row matched. Seven synthetic sensitive/payload markers were absent; artifacts `.tmp/w64-ac08-green-summary.json` and `.tmp/w64-ac08-green-trace/`. AC08/T9 are now PASS at this fixture scope.
- T12 / AC09 provider capability remains **NOT VERIFIED**. Four opt-in canary tests skipped; no external provider or Ollama behavior is claimed.

## Current environment and safety

The full and focused DB tests used isolated MySQL 8.4.13 port 13391 (`app_test`); migration used empty port 13393. Terra gracefully stopped owned instances on 13389, 13390, 13391, and 13392 while preserving datadirs; port 13393 remains live because its root shutdown credential was unavailable and no forced stop or privilege change was made. `.tmp/w64-db84-env.ps1` supplies local DB variables; do not print credential values. Full suite explicitly removed `W6_UPGRADE_DB_URL` to prevent the empty-catalog migration test from targeting a populated schema. Port 3306 was not used.

## Acceptance boundary

See the authoritative [W6.4 T1–T12 and AC01–AC09 report](test-plan-report.md#w64) and [approved plan](../../dev-plan/W6.4-multi-agent.md). AC01 and AC08 are PASS at the frozen policy/hash and fresh joined trace scope. AC09 is NOT VERIFIED as permitted by the plan. Gate B v2, comparative evaluation, and W6.5 remain outside this phase.
