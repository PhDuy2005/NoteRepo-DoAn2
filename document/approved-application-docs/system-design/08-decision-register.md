# 08 — Decision register & source traceability

[Entry point](00-SYSTEM-DESIGN.md) · [Domain model](02-domain-model.md)

Decisions below are **PROPOSED** unless labeled accepted or approved. W6.1 amendments below supersede conflicting clauses in the historical table. This file is a review checklist; approval of a design does not automatically amend approved requirements. D-09 retains its scoped resolution; D-14 to D-17 are accepted as recorded below. Other decisions retain their existing status. Preserve this distinction when resolving contradictions in shared docs.

## Decisions requiring owner approval

| ID | Question / source | Recommended baseline and rationale | If rejected / consequence |
|---|---|---|---|
| D-01 | Architecture & identity | Modular monolith, existing app_user + 1:1 StudentProfile; USER own data only; ADMIN no student-data bypass. One owner lock & input version. | Separate services require cross-service consistency and extra ops; redesign ownership contract. |
| D-02 | Timezone, sleep and preferred duration (FR-PROFILE-002, FR-SCHEDULE-002, BR-PLAN-003) | Asia/Ho_Chi_Minh fixed MVP; Mon–Sun; default sleep/rest 23:00–07:00 **proposed** (split at midnight), target 60m default / editable 30–120, hard session min/max 30/180, daily cap default 240m within 60–720, period ANY default. Preferred time soft, hard cap independent. Recurring blocks and date-specific blocks union; default sleep is protected unavailable. | Owner selects defaults and whether sleep editable. Add profile fields/API/migration if configurable; clarify contradictory examples of 16h/15m vs formal bounds. |
| D-03 | Deadline boundary & task state (BR-PLAN-004, UC-04) | Half-open intervals; session ending exactly at deadline legal (no work after); overdue task not scheduled until user updates deadline, warn. Create requires future deadline; edit deadline to past rejected, existing overdue readable. | Strictly-before requires minute boundary rule and changes validator tests. |
| D-04 | Remaining Effort and check-in correction (FR-TASK-003, FR-MODIFY-002, FR-PROGRESS-001–002, BR-PROGRESS-002, UC-08) | Scheduling never reduces effort. Cumulative actual credits applied to current remaining; Completed credits scheduled duration, partial credits entered actual (< planned), missed 0; cap credit at remaining, not actual statistic. No edit of committed check-ins in MVP; explicit task completion sets remaining 0. UC-08 also asks for estimated remaining; recommend separate explicit re-estimate command later, not silently overwrite formula. Estimate edit before any credits resets remaining; after credits requires explicit re-estimate policy, reject ordinary estimate patch for now. | If corrections/re-estimation required MVP, add compensating ledger entries (versioned), reconcile task status, stale plan and audit; preserve actual history. Owner must resolve UC-08 remaining-input before W8. |
| D-05 | Pin/manual overrides/past conflict (BR-USER-001/003/004, BR-PLAN-001/002/007/008) | Preserve all past, ongoing and checked-in allocations plus future pins during automation. New invalid pinned future blocks proposal until student resolves; preserve active. Manual busy override only explicit audited; manual break exception permitted; other hard rules remain. For manual edits, no modification/deletion of checked-in or ongoing entries; unreported past editable by student only if within current active week, no retroactive AI edit. Historical cap changes: count protected daily allocation, if already above cap, no more new sessions that day; historical excess not a new AI violation. | Manual edit protections and the approved exception policy are recorded in the [W7 decisions below](#w7-owner-decisions-and-w7-01-amendment--2026-12-23). Separate check-in corrections remain governed by D-04. |
| D-06 | Plan revision and cross-week demand | Immutable revision snapshots with stable logical session IDs, one active and latest draft per week; current/next week only. For concurrent planned weeks, strictly reserve outstanding valid future allocations in other active weeks against task remaining regardless of which week is earlier; warn if reservations reduce capacity and block any new overcommit at Apply until the user explicitly replans/removes conflicting allocations. Never count reservations as actual. Past/missed not reserved; check-ins reduce remaining and can flag overbooked future plans. | Without global reservations, same effort can be planned twice across current/next weeks. Owner chooses scheduling priority vs UI simplicity. |
| D-07 | Priority and reason policy (UN-11, BR-PLAN-006, FR-EXPLAIN-001) | Deadline ASC, task importance DESC only for tie, ID tie-break; compare allocation vector against deterministic heuristic under scarcity; preference/fragmentation soft. Do not use course weight even though legacy FR-EXPLAIN-001 mentions it (superseded by explicit task-weight decision). Template grounded explanations; no LLM hallucination. | More optimal solver can replace heuristic later; clarify strict priority across fragmented capacity. |
| D-08 | Iteration and latency (FR-PLAN-003, NFR-PERF-01) | Superseded by W6.1: one initial generation and up to three global repair rounds; 55s compute and 60s execution from acceptedAt, rescue/fallback and bounded sequential/parallel execution. Three LLM roles are not mandatory. | Benchmark provider and choose per-call budgets; do not claim NFR pass yet. The previous interpretation counting the initial generation within three rounds is superseded. |
| D-09 | Archive, status and summaries | **APPROVED 2026-12-15, scoped resolution:** soft archive Course after confirmation every time; W4 previews all linked completed and unfinished tasks, retains completed tasks, soft archives unfinished tasks with Course without changing remaining effort/completion/history; protect ongoing sessions and preserve historical allocations/check-ins; remove future unchecked sessions only through an applied student-confirmed revision; atomicity, stale-confirmation and replay rules apply. Completion rate uses unique eligible logical sessions completed over all committed sessions ended by `asOf`, with zero denominator null and weekly snapshot/ledger version; see [approved D-09 detail](decisions/D-09-archive-impact-and-completion-rate.md). This does not approve D-04 check-in corrections. | Do not re-interpret this approved scope. Implementation and acceptance remain pending at W4/W5/W6/W8/W9 gates; see the detailed decision for exact rules and evidence requirements. |
| D-10 | Contract, conflict details | Keep direct DTO/errors; add optional `details` for structured conflicts; owner input version & revision preconditions, idempotency receipts, fingerprint-confirmed conflict. | See the [W7-02 approval below](#w7-owner-decisions-and-w7-01-amendment--2026-12-23) for the manual session API. The separate preview resource was an alternative. |
| D-11 | Effort estimate assistance (UN-12) | Manual estimate mandatory baseline. Optional user-triggered suggested estimate endpoint, return bounded minutes and basis without auto-save; no free-text transmitted until anonymization/consent design. If owner considers UN-12 must-have, implement rule-based estimate with user confirmation or isolated anonymized LLM adapter. | Determine whether suggestion belongs to MVP; current FR-TASK-002 requires entered estimate but UN-12 allows assistance. |
| D-12 | FE & LLM integration technology | Vue/TS + Vite/Pinia proposed; keep current backend versions; Owner decision 2026-12-16: support OpenAI through an OpenAI-compatible endpoint and Ollama; spike model compatibility, timeout/token budgets and provider privacy for both. No Redis/broker. | Specific models, endpoint/authentication configuration, provider selection or switching, frontend dependency versions and deployment environment remain TBD; runtime integration is not verified. |
| D-13 | Privacy/retention & security deployment | **Accepted policy principles:** unlimited user-owned learning-history retention while the account is active; immediate account deletion without a recovery grace period; one privacy contract for local/cloud AI with minimal pseudonymous numerical inputs and no raw-prompt logging; bounded category-specific audit retention; privacy requirements apply locally. See [detailed D-13](decisions/D-13-data-privacy-lifecycle.md). | Audit periods/categories, backup/provider deletion boundary, any post-deletion security audit, and target deployment controls remain OPEN. Temporary candidate pools are run-local, not assumed permanently retained. Audit periods and deletion boundaries remain OPEN. |

## W7 owner decisions and W7-01 amendment · 2026-12-23

The owner approved these decisions in *W7–W8 — Final Remediation with Owner Approval* for reviewed HEAD 420399d. These decisions amend D-05 and D-10 within the manual-session scope. The [W7 Minor ADR](../../agent-report/dev-plan/W7-manual-edit/minor-adr.md) preserves the earlier decision and compared options.

| Decision | Status | Approved outcome |
|---|---|---|
| W7-01 amendment · F03 Option B | APPROVED | Replace an ended unchecked allocation moved into the future with a new logical session. Preserve the original allocation, independent D-09 counting, and normal replacement check-in eligibility. Same-task moves before start retain identity. |
| W7-02 · D-10 | APPROVED | Require Idempotency-Key and If-Match on manual POST, PATCH and DELETE. Retain the envelope, replay the original receipt and reject changed commands under the same key. |
| W7-03 · D-05 | APPROVED | Warn for rest below 15 minutes. Busy overlap requires explicit fingerprint confirmation and audit. Other hard constraints remain non-overridable. |

## W9 owner decisions · 2026-12-24

Source: owner-provided *W9 — Resolve Review Findings & Finalize Design*, §2, reviewed commit `b35df02`. These decisions amend [UC-08/09](../use-case/use-cases.md#uc-09-re-plan-study-schedule) and [FR-REPLAN-001/002](../functional-requirement/replanning.md) within their stated scope. See the [W9 Minor ADR](../../agent-report/dev-plan/W9-replan/minor-adr.md).

| Decision | Status | Approved outcome |
|---|---|---|
| W9-01 · Option C | APPROVED | Manual REPLAN for any Active plan in the owner's current local week with time remaining. Previous weeks are read-only. Next-week plans are outside REPLAN. Eligibility is independent of recommendation and remaining demand. |
| W9-02 · Option A | APPROVED | Recommend on two actual unaddressed MISSED check-ins or a newly added ONE_OFF busy block affecting the remaining window. Only successful Replan Apply advances durable acknowledgement. Preserve W8 and D-09 history and statistics. |
| W9-03 · Option A | APPROVED | Match editable future sessions by exact task and times, one-to-one on the server. Use added/removed for unmatched sessions and new IDs for compensating allocations. Preserve protected metadata and W7-01/D-09 attribution. |
| W9-04 · Option B | APPROVED | Reject destructive zero-allocation replacements, allow valid partial-capacity Apply, preserve W6-06 and its confirmed archive exception, suppress semantic no-op Active revisions and skip unnecessary model calls when demand is exhausted. |

## W6.1 accepted amendments and decisions

Source: owner W6-UPDATE-BRIEF.md, decision date **2026-12-20**. These amendments do not approve unrelated proposed decisions.

- **D-07 amendment:** preserve BR-PLAN-006 priority vector; compare verified candidates deterministically before versioned soft quality metrics. Critic advice cannot waive hard rules. Soft weights and metric ordering remain OPEN until versioned before evaluation.
- **D-08 amendment:** 55s compute and 60s execution from acceptedAt, queue included; one initial generation plus at most three repairs globally. Rescue verified candidates on errors/budget exhaustion; validate fallback or fail safely. Sequential and bounded parallel execution terminate without late publication.
- **D-10 amendment:** strategy and outcome metadata may be additive; existing lifecycle, SSE and explicit Apply contracts remain intact.
- **D-12 amendment:** Spring AI native tool calling with application-controlled bounded loop; retain OpenAI-compatible and Ollama providers. Real provider capability evidence is required; unsupported or untested is NOT VERIFIED.
- **D-13 amendment:** preserve active-account learning history, immediate deletion, local/cloud privacy and bounded audit principles. Candidate pool is temporary run state; unresolved retention remains OPEN.

### D-14 - Comparative planning architecture - ACCEPTED

Question: how to compare orchestration without assuming multi-agent superiority? Four strategies DETERMINISTIC, WORKFLOW, SINGLE_AGENT and MULTI_AGENT share domain, snapshot, rules, verifier, fallback and lifecycle. Workflow is code-directed; Single-Agent chooses tools and submit; Multi-Agent delegates dynamically. W5 deterministic baseline requires no LLM. Legacy pipeline is historical, not a fifth runtime strategy. Consequence: more paths to test; keep refactor minimal.

### D-15 - Bounded supervisor and subagents - ACCEPTED

Supervisor dynamically delegates to Planner and optional Critic, choosing sequential or parallel independent work. Only Planner generates or repairs allocations; Supervisor selects candidate IDs. At most two concurrent subagents per run, global bounded concurrency, no recursive delegation or DB transaction across model calls. Immutable shared snapshot, isolated contexts and atomic budget/candidate registration; ignore late completions. Critic is advisory. Rescue best deterministically verified candidate as PARTIAL on failure or exhaustion; otherwise validated W5 fallback or safe failure, with stale inputs preventing publication. Preference metrics and thresholds remain OPEN pending versioning.

### D-16 - Native tool calling - ACCEPTED

Use Spring AI native tool callbacks with an application-controlled bounded loop and role allowlists, without an additional orchestration framework. Expose minimal read-only context, validation, baseline, optional scoring, delegation and submit operations; no DB, arbitrary identity, secrets, network, writes or Apply. Validate arguments and trace actual invocations. Provider capability tests must cover tool round trips, malformed arguments, concurrent requests and cancellation.

### D-17 - Configuration-based strategy - ACCEPTED

`edumate.planning.strategy` selects the four values, default WORKFLOW; no frontend selector or automatic routing. Capture immutable strategy and execution-policy identity at enqueue, including provider/model/prompt/rules and budget; review after W11. Preserve lifecycle, and separately record SUCCESS, PARTIAL, FALLBACK, FAILED or STALE, requested versus actual strategy, provenance and execution evidence. Fallback is not AI success; optional Critic omission can be SUCCESS.

## Approval priority

1. D-01/D-02/D-03: architecture, calendar, baseline profile; unblock W1–W4.
2. D-04/D-05/D-06/D-07: accounting, versioning, rules; block W5 onward until resolved.
3. D-08/D-10/D-12: the W6.1 amendments above are accepted; remaining unapproved API, provider and frontend details still require resolution. D-09/D-11 remain scoped to their recorded status; D-13's unresolved privacy details remain OPEN.

## Sources (pinned repository snapshot)

Base URL: `https://github.com/PhDuy2005/NoteRepo-DoAn2/blob/e8aaea780d756e2cd46721249620010870383158/`.

- [Approved requirements analysis](https://github.com/PhDuy2005/NoteRepo-DoAn2/blob/e8aaea7/document/approved-application-docs/requirements_analysis.md), especially §4 User Needs, §9 NFR, §10–13 scope, multi-agent mapping and priorities.
- [UC-01–10](https://github.com/PhDuy2005/NoteRepo-DoAn2/blob/e8aaea7/document/approved-application-docs/use-case/use-cases.md), [FR index](https://github.com/PhDuy2005/NoteRepo-DoAn2/blob/e8aaea7/document/approved-application-docs/functional-requirement/functional-requirements.md), [BR index](https://github.com/PhDuy2005/NoteRepo-DoAn2/blob/e8aaea7/document/approved-application-docs/business-rule/business-rules.md) and detailed files (all groups consulted in current or preceding review).
- [Technology stack](https://github.com/PhDuy2005/NoteRepo-DoAn2/blob/e8aaea7/document/approved-application-docs/technical-decision/technology-stack.md).
- [BE boilerplate](https://github.com/PhDuy2005/NoteRepo-DoAn2/blob/e8aaea7/document/BE-boilerplate/BOILERPLATE.md), [actual backend README](https://github.com/PhDuy2005/NoteRepo-DoAn2/blob/e8aaea7/BE/EduMate/EduMate/README.md), [CI evidence](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/48626096368).
- [Document approval workflow](https://github.com/PhDuy2005/NoteRepo-DoAn2/blob/e8aaea7/.agents/skills/document-approval-workflow/SKILL.md), [recorded UI planning flow](https://github.com/PhDuy2005/NoteRepo-DoAn2/blob/e8aaea7/.agents/skills/ui-design-source-recorder/references/studyflow/planning-flow.md), [execution/replanning](https://github.com/PhDuy2005/NoteRepo-DoAn2/blob/e8aaea7/.agents/skills/ui-design-source-recorder/references/studyflow/execution-replanning.md). UI snapshots dated 2026-10-14; live Figma not inspected.

## Limitations of this design review

The original review at snapshot `e8aaea7` was static only: it did not execute migrations, application code, benchmarks, deployment or new tests. Its CI evidence applied to the backend foundation. These historical limitations do not change the accepted W6.1 amendments above or establish implementation evidence for W6 v2. The UIT API decision gate remains unverified; manual entry remains the documented baseline. Other unapproved design proposals retain their status.
