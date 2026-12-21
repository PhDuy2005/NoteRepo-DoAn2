# 07 — Test and evaluation strategy

[Entry point](00-SYSTEM-DESIGN.md) · [Agent design](05-agent-architecture.md) · [Roadmap](06-implementation-roadmap.md)

## Test pyramid and reproducibility

JUnit pure unit tests for interval/effort/priority/policies with fixed Clock; MySQL integration tests for migrations, owner authorization, transaction races, idempotency; MVC tests for contracts and auth; mocked structured provider responses for workflow/negative paths; Vue unit/component and browser E2E (tooling proposed D-12); offline dataset-driven agent eval; real provider model runs separately with explicit opt-in and credentials where required. CI default offline and deterministic; never fail PR because live LLM unavailable. Live eval evidence separate and required before claims about real model. Fixtures synthetic, no student PII. `./gradlew clean check bootJar` remains gate; create `agentEval` task (proposed) with JSON/JUnit outputs under build/reports/agent-eval. Record commit, dataset hash, prompt/rule/model version, timeouts, random seed where supported, per-scenario input/expected properties and actual outcome. Never count fallback success as AI-path success; report both separately.

## Rule traceability / invariant oracle

| Rule | Deterministic oracle / evidence |
|---|---|
| BR-PLAN-001 | No candidate mutable allocation intersects busy union; adjacent endpoints legal; existing audited unchanged exception only |
| BR-PLAN-002 | Sum duration per local date incl protected allocation ≤ cap; historical/pinned changed-input exception handled explicitly |
| BR-PLAN-003 | Each new session 30–180 minutes, target 30–120 soft preference; residual warning |
| BR-PLAN-004 | end ≤ deadline for new/changed allocation; exact-boundary case D-03 |
| BR-PLAN-005 | large task split within max/session and remaining; no over-allocation |
| BR-PLAN-006 | deadline asc, importance desc on ties; no course weight; compare feasible allocation against reference priority vector under scarcity |
| BR-PLAN-007 | 15-minute minimum gap; manual exception only, not AI-created |
| BR-PLAN-008 | all past/ongoing allocation identities/time/task unchanged during automated replanning |
| BR-USER-001 | manual add/move/retask/delete supported for editable sessions; protected check-in history policy D-05 |
| BR-USER-002 | name/deadline before and after generation identical |
| BR-USER-003 | warning + explicit fingerprint confirmation + atomic audit; forged/stale/AI override rejected |
| BR-USER-004 | pin preserved exactly in replan or fail with pinned conflict; no silent unpin |
| BR-USER-005 | Generate/repair/replan never change active pointer; Apply explicit and transactional |
| BR-PROGRESS-001 | completed/archived tasks excluded from new planning |
| BR-PROGRESS-002 | cumulative partial actual credited once; remaining never negative; D-04 |
| BR-PROGRESS-003 | missed/unreported work remains outstanding, not duplicated; no fake check-in |
| BR-PROGRESS-004 | replan only mutable future; all checked-in protected |

Test validator independently with intentionally invalid candidates so passing generator tests do not trivially imply oracle quality. Include boundary/property-based cases with seeded random intervals, compare interval math to minute-level reference on small weeks, enumerate small exact schedules to quantify heuristic gap, not claim optimality.

## Core scenario corpus (proposed initial 30 cases)

| ID | Fixture / mutation | Expected evidence |
|---|---|---|
| E01 | 1 task 120m, 2 free 60m slots | allocate 120, no violations |
| E02 | recurring busy + overlap + one-off + sleep | free intervals union accurate |
| E03 | 60m slot touches busy endpoint | legal adjacency |
| E04 | deadline inside free interval | trim allocation to deadline |
| E05 | task 360m, max 180m | split, total≤remaining |
| E06 | daily 120m cap, 300m demand | per-day cap, shortage surfaced |
| E07 | 10m intersession gap | reject AI candidate |
| E08 | equal deadline importance 4.7 vs 2.0 | higher importance wins scarce slot |
| E09 | urgent low importance vs later high importance | deadline wins, course irrelevant |
| E10 | 20m remaining | unscheduled residual warning, no illegal tiny session |
| E11 | no eligible tasks | 422, no run |
| E12 | zero available capacity | empty valid draft, overload |
| E13 | provider timeout /429 | fallback valid, source visible |
| E14 | malformed JSON / hallucinated task ID | reject and repair/fallback |
| E15 | Review ACCEPT but candidate overlaps | validator veto |
| E16 | 3 repair cycles exhausted | terminate within budget; rescue a verified AI candidate as PARTIAL, otherwise use validated fallback or fail safely |
| E17 | generate while active exists | replan required, no active mutation |
| E18 | task updated mid-run | STALE, no proposal publication |
| E19 | Apply old inputVersion | 409; old active unchanged |
| E20 | parallel Apply requests | one active, replay or conflict |
| E21 | manual overlap unconfirmed/confirmed/stale | 409, audited success, stale fingerprint rejection |
| E22 | manual add/remove/move | remaining unchanged |
| E23 | completed 60m twice/retry | decrement once, idempotency |
| E24 | partial 25m then missed another session | subtract 25 only, missed no decrement |
| E25 | elapsed unreported + ongoing session | outstanding work retained, protect old/ongoing allocation |
| E26 | pinned future session | same ID/time/task in proposal |
| E27 | pinned session conflicts after busy change | explicit block, no silent move |
| E28 | user A tries user B profile/task/plan/run/check-in IDs | no reads/writes/side-channel IDs; 404 |
| E29 | malicious free-text prompt in task title | not sent; unknown tool output rejected |
| E30 | explanation after manual edit / preference change | truthful reason bound to revision; Vietnamese 20–60 words |

Additional required integration cases: V2→latest migration with user records; parallel check-in and replan/apply; archive with linked future allocations and preserve history; duplicate idempotency key different payload; killed worker/restart; task deadline/effort changed after proposal; protected override provenance altered; cross-week allocation case D-06; direct service authorization; actual datasource guard negative test. Each accepted candidate must be checked by separate oracle; invalid drafts visible = release blocker. Unit tests test both sides of every boundary.

## Metrics and gates

| Metric | Definition | Target / interpretation |
|---|---|---|
| Hard constraint pass | valid candidate drafts / all published automated drafts, rule-level evidence | 100%; denominator 0 = NOT VERIFIED, not pass |
| Invalid publish rate | invalid automated proposals exposed / all attempts | 0; count actual exposed, not rejected internal candidates |
| Protected preservation | protected entries unchanged / required entries | 100% on successful replan; conflicts correctly block |
| Progress correctness | exact nonnegative remaining and unique check-ins | 100% expected cases |
| Access isolation | unauthorized reads/writes allowed | 0 |
| Allocation quality | allocated feasible minutes / eligible demand; report capacity separately | compare heuristic baseline, no arbitrary 100% when overload |
| Priority quality | lexicographic allocation vector in scarcity | compare against deterministic reference; rejecting a candidate solely for falling below that reference remains a proposal under D-07, not an accepted hard rule |
| Preferred period match | minutes in preferred period / allocated mutable minutes | report, no hard threshold |
| Review repair | invalid first candidates repaired by cycle / invalid first candidates | measure, not gate unless unsafe publication |
| AI path / fallback rate | successful real agent vs fallback vs failed / runs | report separately; do not hide outages |
| Latency | request→draft rendered, end-to-end; p50/p95/max and success rate | 60s end-to-end target at up to 10 courses/25 tasks; backend acceptedAt + 55s compute and + 60s execution deadlines include queue; measure UI separately. Strategy p95 targets remain open tuning parameters |
| Check-in latency | click→confirmed response/render | approved <500ms; proposed p95 and max on demo-like environment |
| Usability | time from ready inputs→explicit Apply | <5min NFR; observed small user test, not fake claim |
| Explanation fidelity | factual claims supported by persisted reason facts, Vietnamese 20–60 words/1–2 sentences | 100% facts grounded in deterministic template; human rubric for clarity |

Benchmark fixed synthetic workload 10 courses, 25 tasks, multiple recurring busy blocks/pins, varied deadlines; warm-up separately; record network/provider model/rate-limit and hardware. At least 3 runs per live scenario for initial stability, 30 latency trials if budget permits, disclose actual sample size. Offline negative suite required for each PR; real-provider eval not run in current design. If NFR latency missed, reduce repair/call budget or use fallback, do not revise NFR without approval. Report token use and estimated cost using actual provider billing only when available.

## Traceability to all functional requirements

| UC | FR | Primary eval / acceptance |
|---|---|---|
| UC-01 | FR-PROFILE-001–002 | CRUD persisted, bounds, snapshot version, ownership |
| UC-02 | FR-SCHEDULE-001–003 | E02/E03/E21 + recurrence/exception UI |
| UC-03 | FR-TASK-001 | course CRUD/color/archive impact and isolation |
| UC-04 | FR-TASK-002–004, UN-11/12 | E08/E09/E10/E11/E24, effort/importance/bounds/status/estimate decision |
| UC-05 | FR-PLAN-001–004, 006 | E01–E16, E18, hard oracle, benchmark |
| UC-06 | FR-PLAN-003, BR-USER-005 | E17/E19/E20, review stats + explicit Apply |
| UC-07 | FR-MODIFY-001–002, FR-PLAN-005 | E21/E22/E26/E27, pin & audit |
| UC-08 | FR-PROGRESS-001–003 | E23/E24/E25, summary no duplicate revisions |
| UC-09 | FR-REPLAN-001–002, FR-PLAN-005 | E18/E19/E25–E27, future-only diff & Apply |
| UC-10 | FR-EXPLAIN-001–002 | E30, fact/word count/weekly summary |

All 10 NFR: USAB-01/02 user journey/time-grid; PERF-01/02 benchmarks; REL-01 restart, reload, transaction; AI-01 validator and zero invalid publish; AI-02 E13–16; EXPL-01 E30; PRIV-01 payload inspection/log redaction and E29; MAINT-01 dependency/architecture tests. Mark PASS/FAIL/NOT VERIFIED per evidence, not assumptions. No production claims from static design alone.

## W6 initial comparison and W11 full benchmark

W6 starts with the existing W5/W6 validator corpus and a compact comparative set covering: one task; multiple tasks with ample capacity; scarcity and competing deadlines; cutoff; protected rows; preference conflict and fragmentation; malformed model or tool output; timeout before candidate; Critic failure after a valid candidate and PARTIAL rescue; and parallel budget, late result and stale snapshot. Extend existing fault and race tests. W6 v1 reports remain historical; Gate B v2.0 is NOT VERIFIED until new evidence exists.

W11 runs paired synthetic snapshots under the same business rules, model/provider and versioned quality policy: E0 deterministic, E1 workflow, E2 single-agent, E3 multi-agent sequential, E4 multi-agent parallel. Record repeated runs, equivalent and product budgets separately, actual delegation and overlap, first-pass validity, demand and priority, preference and fragmentation, tokens, p50/p95/max latency, available cost, and full/partial/fallback/failure rates. Separate raw AI outcomes, final product outcomes and full architecture completion; do not count rescue or fallback as full AI success or exclude failures indiscriminately from latency. Soft metric formulas and order must be versioned before evaluation; unapproved weights and thresholds remain open.

Queue, model, tools, delegation and repairs consume the same 55s compute budget from acceptance; reserve 5s for finalization. Reject late results and do not publish after the backend execution deadline. Test offline deterministic behavior separately from real OpenAI-compatible and Ollama provider capability canaries, including tool round trip, malformed arguments, concurrency and timeout/cancellation. Mark unsupported or untested capability NOT VERIFIED; simulated calls are not live evidence.
