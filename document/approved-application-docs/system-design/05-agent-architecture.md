# 05 — Multi-agent architecture

[Entry point](00-SYSTEM-DESIGN.md) · [Domain](02-domain-model.md) · [Eval](07-evaluation-strategy.md)

## 1. Agent topology

Preserve approved Profile Agent → Planning Agent → Review Agent and orchestrator (requirements §12). Replan is a mode of same pipeline, not a fourth independent planner. Explanation is a read-side module using facts from decisions, not a mandatory extra LLM call. Effort suggestion optionally uses isolated estimate adapter (D-11). Spring AI `ChatClient` adapters with explicit per-role prompt and structured response; OpenAI through an OpenAI-compatible endpoint and Ollama are the providers selected by the owner on 2026-12-16; specific models, endpoint configuration, authentication and provider selection or switching remain open pending integration spikes. Runtime integration has not yet been verified. Agents cannot invoke write tools, access DB, read JWTs, or change user data. No framework-specific multi-agent runtime needed beyond orchestration service and Spring AI.

```mermaid
flowchart TD
  R[PlanningRun GENERATE / REPLAN] --> S[Capture immutable snapshot]
  S --> P[Profile Agent: workload insight]
  S --> B[Deterministic budget / slots]
  P --> O[Orchestrator]
  B --> O
  O --> G[Planning Agent: candidate sessions]
  G --> V[Deterministic Validator]
  V --> H[Review Agent: critique / targeted feedback]
  H --> J{Valid and quality adequate?}
  J -->|yes| L[Revalidate exact candidate]
  J -->|no; retry budget| G
  J -->|budget exhausted / provider failure| F[Rule-based fallback]
  F --> L
  L -->|pass and fresh snapshot| D[Persist DRAFT]
  L -->|fail / stale| X[FAILED / STALE; retain active plan]
  D --> U[Student review and explicit Apply]
  U --> C[Revalidate live inputs and commit ACTIVE]
```

## 2. Shared deterministic input contract

`PlanningSnapshot` immutable: `runId` internal (not sent unless alias), `mode`, `weekStart`, `zoneId`, `cutoff`, `inputVersion`, `baseActiveRevisionId`, `rulesVersion`, `preferences`, `busyIntervals`, `freeIntervals`, `tasks`, `protectedSessions`, `previousFutureAllocations`, `overrides`. Task eligibility: same-owner, not archived, remaining>0, deadline>cutoff; allow tasks with deadline after week end (early work after more urgent deadlines); overdue unschedulable by hard rule, expose warning. Reserve outstanding future allocations in other active weeks under D-06 (do not reduce persisted remaining). No session outside target week or before cutoff unless protected historical. Unreported past not subtracted as progress. Fixed/pinned/ongoing/checked-in allocations copied exactly. Candidate only includes mutable future suggestions; orchestrator reconstructs protected set, never relies on LLM to return it. Keep stable IDs only for explicitly matched existing future allocations with same task; validate duplicate mapping and preserve protected IDs.

Example **provider-safe DTO** (synthetic values; no PII):

```json
{"weekStart":"2027-01-04","zone":"Asia/Ho_Chi_Minh","cutoff":"2027-01-04T00:00:00+07:00","preferences":{"targetMinutes":60,"minMinutes":30,"maxMinutes":180,"dailyMaxMinutes":240,"breakMinutes":15,"preferredPeriod":"EVENING"},"tasks":[{"ref":"T1","type":"PROJECT","deadline":"2027-01-06T20:00:00+07:00","remainingMinutes":180,"importanceTenths":47}],"freeSlots":[{"ref":"S1","start":"2027-01-04T19:00:00+07:00","end":"2027-01-04T22:00:00+07:00"}],"protected":[]}
```

Aliases per run (T1/S1/P1), no names/notes/lecturer/email/username/DB IDs/raw busy titles; no credentials. Times and patterns still potentially identifying, minimize payload and document third-party processing. Free slots derived in Java. Internal snapshot only includes necessary numerical facts, IDs and interval evidence, not free-text profile or passwords. Hash canonical serialized snapshot with SHA-256; persist rule version, provider/model/prompt version, attempt count and validator codes. Default no raw prompts/responses in logs; no chain-of-thought capture. Only short rationale facts.

## 3. Roles and contracts

| Role | Receives | Produces | Trust boundary |
|---|---|---|---|
| Profile Agent | numeric workload/budget/preferences | `{focusHints:[enum],riskHints:[{taskRef,code}]}` | advisory only; exact budget/overload computed in Java |
| Planning Agent | snapshot + hints + structured repair feedback | `{sessions:[{taskRef,start,end,existingRef?,reasonCodes:[]}],notesCodes:[]}` | no writes; unknown refs, extra fields, invalid times rejected |
| Review Agent | same snapshot + candidate + deterministic violations | `{verdict:ACCEPT/REVISE,issues:[{code,taskRef?,sessionRef?,suggestionCode}]}` | cannot waive hard constraints; verdict advisory |
| Orchestrator | trusted services + results | validated immutable draft or failure | only service with proposal persistence authority |
| ExplanationService | verified allocation reason facts | Vietnamese 20–60 words, 1–2 sentences | template default; optional LLM paraphrase validated against facts |

Use strict typed DTO deserialization, enum allowlist, no markdown wrapping required, bounded candidate count (e.g. 336 maximum for 7*24*60/30; actual budget lowers this), response bytes and token caps. Reject invented references, non-minute-aligned timestamps, malformed/duplicate entries, conflicting retained IDs. Reason codes e.g. `EARLIER_DEADLINE`, `IMPORTANCE_TIEBREAK`, `TASK_SPLIT`, `PREFERRED_PERIOD_MATCH`, `CAPACITY_LIMIT`, `MANUAL_EDIT`, `PRESERVED_PIN`; Java verifies each before persistence, discards unsupported reason. Explanations never cite course weight. Manual edit must regenerate factual reason or label as student-selected; no stale AI explanation after move.

## 4. Deterministic constraint validator

Input: exact assembled candidate, snapshot, generation mode, provenance. Output violations with ruleId, code, logical/session ref, date, evidence. Run both before draft publication and live Apply; canonical candidate digest recorded. Hard violations are never downgraded by model. Check:

- owned and eligible task references, start/end minute-aligned, positive duration, same local day/week, cutoff for mutable sessions;
- BR-PLAN-001 busy overlap (half-open), no session overlaps, daily max (002), length 30–180 (003), end ≤ deadline (004; D-03), cumulative outstanding allocations including reservations in other active weeks ≤ remaining (FR-PLAN-002, D-06); no new manual override provenance from model;
- task split (005) follows size and remaining; priority ordering under scarcity (006) lexicographic deadline ASC, importance DESC, stable task ID ASC, not course weight; 15-min buffer (007), immutable historical/pinned/checked-in sessions (008, BR-USER-004, BR-PROGRESS-004);
- immutable task title/deadline (BR-USER-002), no completed task new session (BR-PROGRESS-001). Protected past can violate today's changed inputs; do not retroactively invalidate history. Future pinned conflict is explicit blocking condition. Existing confirmed manual busy override is exempt only for identical audited allocation & conflicts, never created or extended by AI.

Priority under scarcity is not simply chronological session order: earlier-deadline task must not be displaced by lower-priority feasible work in scarce compatible capacity. Proposed deterministic acceptance benchmark: compare candidate allocation by priority vector against deterministic fallback allocation; reject candidate when lexicographic vector is worse (D-07). This guarantees no regression against reference heuristic, not global optimality. Review Agent critiques fragmentation, distribution, preference match and explanation adequacy. Unscheduled residual <30 min flagged `BELOW_MIN_SESSION`; do not break min to fill it. Warnings include remaining demand, effective capacity, allocated minutes, shortfall, overdue tasks and deadline-specific risks; avoid double counting missed allocation (already in remaining).

## 5. Rule-based fallback

Deterministic greedy with stable tie-break. Normalize free slots (merge busy, subtract sleep, protected sessions and their break buffers), compute local daily remaining budget. Sort tasks deadline asc/importance desc/id. For each task, scan feasible slots before min(deadline,weekEnd), choose preferred period and spread across days as soft preference only after preserving feasible urgent allocation; choose duration bounded by target, max length, slot length, budget and remaining. Avoid creating remainder <30 where adjustment possible (e.g. 80 = 40+40, not 60+20). Respect 15-minute gap and subtract chosen allocation from free intervals and daily capacity; reserve known pinned minutes per task and outstanding future allocations in other active weeks before allocating. No automatic allocation of overdue/completed/archived task. Validate output; if fails, return safe failure, never publish invalid draft. If no capacity, empty valid draft plus warning. Compare candidate priority vector to baseline. Algorithm is heuristic, not proof of optimal schedule; measure against small exact enumeration in evals.

## 6. Bounded orchestration and failure

Proposed interpretation FR-PLAN-003: 1 initial Planning+Review cycle and at most 3 repair cycles (D-08); deadline takes precedence over iteration count. One Profile call, max 4 Planning and 4 Review calls logically, but 15s target implies most runs ≤1 repair; call budget stops earlier. Set end-to-end worker deadline relative to accepted time (proposed 12s processing budget, reserve 3s for queue/poll/persistence); bounded request timeout based on remaining deadline, no nested transport retries that exceed deadline. If provider timeout/429/invalid JSON or deadline exhausted, use precomputed validated fallback; if no usable fallback, FAILED with safe message. Max tokens and model IDs configurable; record latency/call count/usage/attempts. No unbounded agent recursion. Profile failure skips hints and continues fallback or planner within budget; review outage defaults to fallback if real multi-agent path not complete. Only mark source AI when Profile/Planning/Review completed and exact candidate passed; MIXED for hybrid where appropriate, explain fallback clearly. Never claim benchmark achieved until measured.

Run claim: QUEUED→RUNNING atomic compare-and-set; finish only if still RUNNING and before lease recovery, using unique run→revision constraint. A superseded or input-changed run → STALE, no draft. New run may supersede latest draft only on successful publication (old active untouched); terminal failure retains prior draft if still valid. On process restart mark expired in-flight run FAILED; queued jobs not past deadline may be dispatched. No provider response can publish after terminal status. Apply is independent student command; revalidate live constraints. Check-in or task edit during LLM compute makes proposal stale. Capture evidence in deterministic tests.

## 7. Security and explainability

No tools on agent; treat input and model output as untrusted data. Prompt injection in title/notes cannot enter LLM baseline; aliases map only at service boundary. No model-side direct network or code execution. Validate output schema plus semantic invariants, rate limit generation per owner and global concurrency; optional cancellation is deferred unless API contract added. Logs safe metadata. Template example (Vietnamese): “Phiên học này được xếp vào buổi tối phù hợp với thời gian bạn ưu tiên. Task có hạn nộp gần nên được bố trí trước các công việc ít cấp bách hơn.” Render only if both facts true; fallback explanation from verified deadline and actual duration, manual sessions labeled clearly. Weekly summary optional ≤100 words. UI warning/overload computed without asking LLM to invent totals.
