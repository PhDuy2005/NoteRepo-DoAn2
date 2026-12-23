# 05 — Multi-agent architecture

[Entry point](00-SYSTEM-DESIGN.md) · [Domain](02-domain-model.md) · [Eval](07-evaluation-strategy.md)

<a id="1-agent-topology"></a>
## 1. Strategy topology (W6 v2.0)

Owner decisions D-14–D-17 (2026-12-20) replace the fixed three-role pipeline. Four strategies share snapshot, aliases, business rules, verifier, fallback, budget, tracing, persistence, draft publication and explicit Human Apply. Replan uses the same contracts. Git history preserves the v1 pipeline; it is not a fifth runtime strategy.

- **DETERMINISTIC:** W5 scheduler, no LLM; distinguish intentional selection from AI fallback.
- **WORKFLOW:** code controls fixed conditional flow, Planner generation, deterministic validation and bounded repair. Profile and Review LLM calls are optional; code computes capacity and risk.
- **SINGLE_AGENT:** model chooses read-only tools and submit in a bounded loop; Java-controlled retries alone do not qualify.
- **MULTI_AGENT:** Supervisor dynamically delegates to Planner and optional Critic, sequentially or in parallel. Only Planner generates or changes allocations; Supervisor selects candidate IDs. Critic is advisory, never overrides hard rules.

Backend configuration `edumate.planning.strategy` defaults to WORKFLOW; capture strategy and execution policy at enqueue, immutable throughout the run. No UI selector or automatic router. Reassess after W11. Actual delegation and parallel overlap require evidence, not role labels.

## 2. Shared deterministic input contract

`PlanningSnapshot` immutable: `runId` internal (not sent unless alias), `mode`, `weekStart`, `zoneId`, `cutoff`, `inputVersion`, `baseActiveRevisionId`, `rulesVersion`, `preferences`, `busyIntervals`, `freeIntervals`, `tasks`, `protectedSessions`, `previousFutureAllocations`, `overrides`. Task eligibility: same-owner, not archived, remaining>0, deadline>cutoff; allow tasks with deadline after week end (early work after more urgent deadlines); overdue unschedulable by hard rule, expose warning. Reserve outstanding future allocations in other active weeks under D-06 (do not reduce persisted remaining). No session outside target week or before cutoff unless protected historical. Unreported past not subtracted as progress. Fixed/pinned/ongoing/checked-in allocations copied exactly from persisted allocations, including source, reason metadata and override provenance. Candidate only includes mutable future suggestions; orchestrator reconstructs protected set, never relies on LLM to return it. In REPLAN, the server keeps future editable IDs only for exact task/start/end matches, deterministically and one-to-one. [W9-03](08-decision-register.md#w9-owner-decisions--2026-12-24)

Example **provider-safe DTO** (synthetic values; no PII):

```json
{"weekStart":"2027-01-04","zone":"Asia/Ho_Chi_Minh","cutoff":"2027-01-04T00:00:00+07:00","preferences":{"targetMinutes":60,"minMinutes":30,"maxMinutes":180,"dailyMaxMinutes":240,"breakMinutes":15,"preferredPeriod":"EVENING"},"tasks":[{"ref":"T1","type":"PROJECT","deadline":"2027-01-06T20:00:00+07:00","remainingMinutes":180,"importanceTenths":47}],"freeSlots":[{"ref":"S1","start":"2027-01-04T19:00:00+07:00","end":"2027-01-04T22:00:00+07:00"}],"protected":[]}
```

Aliases per run (T1/S1/P1), no names/notes/lecturer/email/username/DB IDs/raw busy titles; no credentials. Times and patterns still potentially identifying, minimize payload and document third-party processing. Free slots derived in Java. Internal snapshot only includes necessary numerical facts, IDs and interval evidence, not free-text profile or passwords. Hash canonical serialized snapshot with SHA-256; persist rule version, provider/model/prompt version, attempt count and validator codes. Default no raw prompts/responses in logs; no chain-of-thought capture. Only short rationale facts.

## 3. Roles and contracts

Planner returns typed candidates with task aliases and session intervals; reject invented references, malformed timestamps and duplicate mappings. Supervisor selects candidates or delegates generation/repair; it cannot contribute allocations. Critic evaluates soft quality only. The deterministic verifier alone enforces hard rules. Context/risk analysis is deterministic, not a required Profile LLM. Explanation remains grounded in verified facts.

Spring AI native tool callbacks and an application-controlled bounded loop provide role-allowlisted free-slot/demand/capacity, validation, optional score, baseline, delegation and submit operations. Validate arguments and preserve tool-call/response messages; system instructions and user context use separate messages. No DB query, arbitrary owner, credentials, network, write or Apply tools. Trace actual calls; verify tool round trips, malformed arguments, concurrency and cancellation on each real provider. OpenAI-compatible and Ollama remain supported; unsupported or untested capabilities are NOT VERIFIED.

Use strict typed DTO deserialization, enum allowlist, no markdown wrapping required, bounded candidate count (e.g. 336 maximum for 7*24*60/30; actual budget lowers this), response bytes and token caps. Reject invented references, non-minute-aligned timestamps, malformed/duplicate entries, conflicting retained IDs. Reason codes e.g. `EARLIER_DEADLINE`, `IMPORTANCE_TIEBREAK`, `TASK_SPLIT`, `PREFERRED_PERIOD_MATCH`, `CAPACITY_LIMIT`, `MANUAL_EDIT`, `PRESERVED_PIN`; Java verifies each before persistence, discards unsupported reason. Explanations never cite course weight. Manual edit must regenerate factual reason or label as student-selected; no stale AI explanation after move.

## 4. Deterministic constraint validator

Input: exact assembled candidate, snapshot, generation mode, provenance. Output violations with ruleId, code, logical/session ref, date, evidence. Run both before draft publication and live Apply; canonical candidate digest recorded. Hard violations are never downgraded by model. Check:

- owned and eligible task references, start/end minute-aligned, positive duration, same local day/week, cutoff for mutable sessions;
- BR-PLAN-001 busy overlap (half-open), no session overlaps, daily max (002), length 30–180 (003), end ≤ deadline (004; D-03), cumulative outstanding allocations including reservations in other active weeks ≤ remaining (FR-PLAN-002, D-06); no new manual override provenance from model;
- task split (005) follows size and remaining; priority ordering under scarcity (006) lexicographic deadline ASC, importance DESC, stable task ID ASC, not course weight; 15-min buffer (007), immutable historical/pinned/checked-in sessions (008, BR-USER-004, BR-PROGRESS-004);
- immutable task title/deadline (BR-USER-002), no completed task new session (BR-PROGRESS-001). Protected past can violate today's changed inputs; do not retroactively invalidate history. Future pinned conflict is explicit blocking condition. Existing confirmed manual busy override is exempt only for identical audited allocation & conflicts, never created or extended by AI.

Priority under scarcity is not simply chronological session order: earlier-deadline task must not be displaced by lower-priority feasible work in scarce compatible capacity. D-07 compares verified candidates by the BR-PLAN-006 priority vector before soft metrics. Comparison against deterministic fallback as a rejection threshold remains a proposal, not an approved hard rule; it would guarantee no regression against the reference heuristic, not global optimality. Critic may critique fragmentation, distribution, preference match and explanation adequacy. Unscheduled residual <30 min flagged `BELOW_MIN_SESSION`; do not break min to fill it. Warnings include remaining demand, effective capacity, allocated minutes, shortfall, overdue tasks and deadline-specific risks; avoid double counting missed allocation (already in remaining).

## 5. Rule-based fallback

Deterministic greedy with stable tie-break. Normalize free slots (merge busy, subtract sleep, protected sessions and their break buffers), compute local daily remaining budget. Sort tasks deadline asc/importance desc/id. For each task, scan feasible slots before min(deadline,weekEnd), choose preferred period and spread across days as soft preference only after preserving feasible urgent allocation; choose duration bounded by target, max length, slot length, budget and remaining. Avoid creating remainder <30 where adjustment possible (e.g. 80 = 40+40, not 60+20). Respect 15-minute gap and subtract chosen allocation from free intervals and daily capacity; reserve known pinned minutes per task and outstanding future allocations in other active weeks before allocating. No automatic allocation of overdue/completed/archived task. Validate output; if fails, return safe failure, never publish invalid draft. If no capacity, empty valid draft plus warning. Compare candidate priority vector to baseline. Algorithm is heuristic, not proof of optimal schedule; measure against small exact enumeration in evals.

## 6. Bounded orchestration and failure

From acceptedAt, compute deadline is 55s including queue; execution deadline is 60s. Reserve five seconds for closing the candidate pool, rescue/fallback, live validation and persistence. No new reasoning after compute deadline; reject late results and never publish after execution deadline. One initial generation and at most three repair rounds share the global run budget. Call counts and strategy p95 are tuning parameters, not approved thresholds.

Multi-Agent allows at most two simultaneous subagent invocations per run, bounded globally, without recursive delegation or holding a DB transaction during model calls. Share an immutable snapshot, isolate invocation contexts, atomically account budgets and register immutable candidate IDs. Cancel or ignore late completions. No blind merge of independently allocated subject partitions.

Keep verified candidates in run-local memory. On Critic failure or compute exhaustion, rescue the best verified candidate as PARTIAL, ordered by BR-PLAN-006 priority vector, then versioned soft metrics and deterministic tie-break. If none exists, use validated W5 fallback; invalid fallback means FAILED. Stale input means STALE and no publication. Optional Critic omission alone may still be SUCCESS. Final validation and explicit Apply remain mandatory. Quality weights and soft metric ordering remain open until versioned before evaluation.

Run lifecycle remains QUEUED, RUNNING, SUCCEEDED, FAILED, STALE; execution outcome separately records SUCCESS, PARTIAL, FALLBACK, FAILED, STALE. Record requested and actual strategy, provenance, termination, versions, elapsed, calls, tools, roles, delegation and parallel evidence. Fallback is not AI success. Terminal results are immutable; Apply revalidates live constraints.

Run claim: QUEUED→RUNNING atomic compare-and-set; finish only if still RUNNING and before lease recovery, using unique run→revision constraint. A superseded or input-changed run → STALE, no draft. New run may supersede latest draft only on successful publication (old active untouched); terminal failure retains prior draft if still valid. On process restart mark expired in-flight run FAILED; queued jobs not past deadline may be dispatched. No provider response can publish after terminal status. Apply is independent student command; revalidate live constraints. Check-in or task edit during LLM compute makes proposal stale. Capture evidence in deterministic tests.

## 7. Security and explainability

Business-data tools are read-only; delegation and submit are role-allowlisted orchestration operations, not direct writes or Apply. Treat input and model output as untrusted data. Prompt injection in title/notes cannot enter LLM baseline; aliases map only at service boundary. No model-side direct network or code execution. Validate output schema plus semantic invariants, rate limit generation per owner and global concurrency; optional cancellation is deferred unless API contract added. Logs safe metadata. Template example (Vietnamese): “Phiên học này được xếp vào buổi tối phù hợp với thời gian bạn ưu tiên. Task có hạn nộp gần nên được bố trí trước các công việc ít cấp bách hơn.” Render only if both facts true; fallback explanation from verified deadline and actual duration, manual sessions labeled clearly. Weekly summary optional ≤100 words. UI warning/overload computed without asking LLM to invent totals.
