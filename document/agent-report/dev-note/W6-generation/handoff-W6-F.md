# W6-F handoff — 2026-12-17

**Historical checkpoint, superseded by the [final report](test-plan-report.md#final-verification---2026-12-17).** W6 technical gates are complete; the unfinished items below describe the earlier handoff.

[Note index](../W6-generation.md) · [Plan](../../dev-plan/W6-generation.md) · [Phase definitions](../../dev-plan/W6-generation/detail-design.md) · [AC](acceptance-criteria.md) · [Test report](test-plan-report.md) · [Implementation contract](../../dev-plan/W6-generation/implementation-contract.md)

## Scope and checkpoint

Owner instruction: close each gate with sufficient evidence and hand off unfinished work, after existing finite jobs finish, without interrupting running processes. A–E contain implementation, but **A–E are not fully accepted; W6 and Release Gate B remain open**. F inherits the unfinished checks below as well as its own fault, provider, measurement and handover work. Do not describe F as only documentation cleanup.

Checkout: `D:\CodeLearning\NoteRepo`, branch `w6`, HEAD `785186238ff428e66e0088e171b17c452e244803`. Implementation, tests and this note include modified and untracked files. They are uncommitted/unpushed. Preserve the whole working tree; HEAD alone cannot reproduce it. Before continuing, record `git status --short`, a diff, and hashes of changed/untracked source files. Approved application documents have not been amended by this work.

No live child agents or finite W6 test/build processes were observed at handoff. Long-lived backend, test-provider and database services were preserved. The coordinator did not stop a process to establish this checkpoint.

## Phase register

| Phase | Checkpoint | What prevents acceptance |
|---|---|---|
| A — contracts | Implementation contract written; owner empty-Apply decision recorded | Reconcile remaining OPEN/partially decided plan ADR entries against implemented choices; audit final DTO/envelope/headers against code and FE. Engineering choices are not new approved product requirements |
| B — durable worker | Migration, repository queue/lease, worker, polling implemented; bounded integration and real-process recovery checks PASS | Forced same-row competing claims/exactly-one publication, edit during computation, final-build replay and real transport resource cancellation |
| C — providers | Three roles, strict parsing, bounded repair/fallback and safe metadata implemented; fake tests and real capability checks PASS | Final application must publish a real-model AI revision; production-budget fault/cancellation evidence and representative corpus remain incomplete |
| D — commands/archive | Apply/discard, receipts, live validation and atomic archive implemented; targeted transaction tests PASS | Complete fault injection, forced edit/check orderings, runtime command/status/header matrix and actual multiweek browser flow |
| E — FE | API integration and intercepted visual review exist | Latest final targeted/type-check result is not consolidated; full regression has unresolved failures; actual login-to-planning/archive E2E is incomplete; final critical guards need review |
| F — verification/handover | Some provider/process/latency work already executed | PMD, final full gates, unresolved A–E checks, representative accepted-to-terminal/UI measurements and per-AC acceptance |

## Closed checks and remaining gates

These are executable checks at stated snapshots, not replacement acceptance criteria. Original AC01–08 remain PENDING in the linked AC register.

| Check | Result | Evidence and boundary |
|---|---|---|
| Java main/test compilation | PASS, closed at checkpoint | `BE/EduMate/EduMate`: `.\gradlew.bat compileJava compileTestJava --no-daemon --console=plain`; `build/w6-checkpoint-compile.log`, exit 0 |
| Checkstyle main/test | PASS, closed at checkpoint | `.\gradlew.bat checkstyleMain checkstyleTest --continue --no-daemon --console=plain`; `build/w6-checkstyle-final-attempt.log`, exit 0; no rules suppressed |
| Dedicated migration upgrades | PASS, bounded check closed | V5→latest, V6→latest, V7→V8, 3/3; exact command/environment in test report; `build/w6-upgrade-tests.log`, `build/w6-upgrade-results/` |
| Summary/worker integration | PASS, bounded check closed | 3 tests; `.\gradlew.bat test --no-daemon --console=plain --tests '*PlanningSummaryTest' --tests '*PlanningWorkerIntegrationTest'`; `build/w6-summary-tests.log`, `build/w6-summary-results/` |
| Archive transactional checks | PASS, bounded check closed | Archive integration 4 + adapter 2 in `build/w6-archive-current-results/` (use the two relevant class XMLs); deterministic same-key DB lock-wait test 4/4 in `build/w6-archive-lock-test.xml`; does not prove every fault/race ordering |
| Real-process replay/isolation/recovery/queue | PASS, bounded check closed | `.tmp/w6-worker-verification-report.md`; immutable jar hash below; restart used a deliberately stalled fake provider, not a real model |
| PMD | FAIL, open | Last report 17 main / 11 test findings; `build/w6-quality-current.log`, `build/w6-lock-quality.log`, `build/reports/pmd/{main,test}.xml`; not rerun after last formatting edits |
| Full backend release gate | NOT RUN on final source, open | Earlier `check bootJar` had 193 tests, 0 failures, 3 skips and bootJar PASS, but command FAIL on quality; `build/w6-check.log`. Later targeted/formatting edits require final regression |
| FE final regression/type-check/build | NOT VERIFIED as a final set, open | Earlier full current run reported 8 failures vs 6 baseline failures; two additional failures were unresolved at last report. Preserve baseline distinction; obtain final retained output before claiming closure |
| Browser with actual backend | Incomplete, open | Intercepted fixtures support layout review only. Actual harness timed out at post-login navigation, before completed planning/archive flow; no E2E PASS |
| W6 AC01–08 / Release Gate B | PENDING / OPEN | No waiver or narrowed acceptance; consult linked AC table |

## Decisions and environment

- W6-06, owner direct response, 2026-12-16: ordinary Apply rejects valid empty drafts (`EMPTY_DRAFT`); adjust inputs and regenerate. Owner clarification on the same date permits an empty resulting schedule only in explicitly confirmed archive-and-Apply bound to the impact fingerprint and every affected revision.
- OpenAI-compatible provider: `OPENAI_BASE_URL=http://localhost:20128/v1`; select `OPENAI_MODEL=cx/gpt-6-luna` or `cx/gpt-6.2-sol` through environment. Both IDs were observed and capability-tested. Keep the API key in ignored local configuration, never in docs/logs. No additional owner secret is currently needed for the configured local tests; verify endpoint availability when resuming.
- Ollama: `qwen3:4b-instruct`. Original CPU service `:11434` was preserved; separate GPU service `:11435` was verified using RTX 4060 Laptop 8 GiB. Cold-load timing must be reported separately from warm samples.
- Ignored BE files: `.env.w6-provider`, `.env.w6-verification`, `.env.w6-runtime`, `.env.w6-worker-verify`. Load locally without printing values. The example configuration contains public settings only.
- Integrated archive is feature-gated. Local runtime needs both `PLANNING_ARCHIVE_APPLY_ENABLED=true` and `COURSE_ARCHIVE_SESSION_STATE=INTEGRATED`; do not advertise acceptance merely because flags are enabled.
- Remaining plan ADR entries need reconciliation, not a blanket request for the owner to repeat recorded choices. Escalate only a real unresolved product decision, with options and consequence.

## Work order for the next coordinator

1. Preserve and inventory the dirty tree, ignored evidence and current services. Root coordinates; Luna/Terra execute implementation/tests. User allows at most six Luna/Terra concurrently, subject to actual tool capacity. Root reviews FE directly or delegates review to another 6.1-Sol; that reviewer must not implement FE. Do not commit/push without a request covering the implementation.
2. Resolve PMD through focused refactoring and affected tests, without suppressing rules or weakening checks. Reconfirm persistence queries and locks live on repository interfaces; services own business/transaction coordination.
3. Reconcile FE failure output against the detached baseline at `D:\CodeLearning\NoteRepo-baseline-w6` (HEAD above, 183/189 PASS and 6 failures across four files). Obtain retained results for final W6 targeted tests, `npm.cmd run type-check`, `npm.cmd test`, `npm.cmd run build`. Do not classify the two extra failures as baseline without evidence.
4. Review final FE guards: selected-week/account epoch after every await; old draft cannot be applied under a new week; complete archive preview published atomically only after all candidate/base/task loads; current version comes from versioned reads rather than immutable base creation version; confirmation requires exact complete reviewed revision set; receipt parser checks IDs, duplicates and revision-set equality. Re-review changes even where a previous source issue was reported fixed.
5. Repair/diagnose actual login harness `FE/scripts/w6-real-runtime.cjs`, then run real Generate→poll→review→Apply/discard and multiweek archive against verified runtime/database. Separate mock layout proof from real API/browser proof. Intercepted archive fixtures contained inconsistent demand/allocation/shortfall totals and require semantic correction before using those totals as evidence. Keep desktop/mobile screenshots and real proxy/build identity.
6. Finish B/D fault matrix: force two JVMs to claim the same row and assert one publication; input edits between capture and publish; late/expired results; ordinary Apply stale/replay/empty/conflict and discard 204/If-Match/headers; archive faults at each step with complete rollback, both edit/check orderings and history/ongoing/pin boundaries. Existing simultaneous-start tests do not prove both forced orderings.
7. Prove real production transport cancellation/resource bounds (the 600 ms interruptible fake test is insufficient). Run real-model publication through the application and confirm persisted provenance, safe logs and fallback semantics.
8. With isolated guarded databases, run final backend `.\gradlew.bat --no-daemon clean check bootJar` exclusively, and final FE gates. Keep cleanup suites separate from browser data. Build an immutable jar copy, record SHA-256 and source manifest including untracked files, then repeat affected runtime checks against that artifact. Never overwrite a jar used by a running JVM.
9. Complete F measurements: accepted-to-terminal and visible UI latency, cold/warm conditions, raw samples, fallback rates and declared percentile method. Existing three samples per scenario are exploratory. Update actual Test Report and AC evidence; close only proven gates, carry remaining blockers explicitly.

## Runtime and evidence inventory

Last observed listeners on 2026-12-17: backend `18081` PID 25060; worker verification JVMs `18082` PID 51024 / `18083` PID 45136; fake fault provider `18084` PID 41180; queue API `18085` PID 17988. No `5173` listener was observed at this checkpoint; recheck before starting FE. Earlier two Vite instances bound IPv4/IPv6 differently, so confirm actual proxy target, not just a printed origin. PIDs are observations and may change. Preserve unrelated services.

Dedicated containers from execution: `edumate-w6-runtime` MySQL `13381`, `edumate-w6-worker-verify` MySQL `13382`, `edumate-w6-qa-20261216` MySQL `13377`, `edumate-w6-ollama-gpu` `11435`; original Ollama `11434`. Recheck live health and resolved datasource before any fixture cleanup. Upgrade catalogs used `13378–13380` and must be freshly isolated/guarded if recreated.

Runtime checkpoint jar `build/w6-runtime-current2.jar` / `build/w6-worker-verify-9a246207.jar`: SHA-256 `9a24620783be7b4b3e1106c94d1c602af8eb1f9b7cbdf40c9516656462a2d13b`. It includes the archive receipt correction but predates final formatting; it does not establish final-source acceptance.

Provider evidence: `build/w6-provider-final-results/` (six tests, real alternate-model capability); `build/w6-corpus-v1-openai.xml`, `build/w6-corpus-ollama-corrected.xml`, `build/w6-corpus-ollama-gpu.xml`. Prompt `w6-v1`, hash `f70219068fab6116b8ff9a7af3fbe0a0a1258ede287efd7a2a76febd0966881f`. OpenAI normal corpus achieved AI 3/3; GPU Ollama normal AI 1/3; overload cases fell back. Capability spikes use 90 seconds, production provider budget is 12 seconds. `w6-corpus-ollama-STALE-OPENAI.xml` is explicitly invalid as Ollama evidence. Full timings and exact execution commands remain in the test report.

Local visual artifacts: `.tmp/w6-visual/`, including desktop/mobile, empty/stale/confirmation/archive screenshots and layout metrics; synthetic intercepted API only. Worker exact commands: `python .tmp/w6-worker-runtime.py`, `python .tmp/w6-worker-restart.py`, `python .tmp/w6-worker-queue.py`; fault server startup and limitations are in `.tmp/w6-worker-verification-report.md`. These scripts can create test data/processes: inspect their isolated target first. Build and `.tmp` artifacts are local/ignored and must be preserved or sanitized/exported before cleanup; repository links alone do not make them durable shared evidence.

## Completion report required from F

Report changed files and reasons, exact commands with exit codes and PASS/FAIL/NOT RUN, source/artifact identity, actual database and browser targets, per-AC closure, remaining defects/decisions, and explicit Release Gate B status. Keep Test Plan distinct from Test Report. Approved documents require explicit amendment authorization. Do not mark W6 complete while a release blocker remains.
