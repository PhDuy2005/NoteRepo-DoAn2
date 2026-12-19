# 06 — Implementation roadmap

[Entry point](00-SYSTEM-DESIGN.md) · [Decisions](08-decision-register.md) · [Eval](07-evaluation-strategy.md)

This is a dependency-driven implementation plan, not actual GitHub tickets or calendar commitments. At the historical baseline `e8aaea7`, auth/user/security and Flyway V1/V2 existed, 95 local tests were reported and CI success was verified in the previous review; application-domain UCs were not yet implemented at that baseline. These are historical observations, not current implementation status. Keep branches/PR small and use existing CI; no direct main commits if working via agent. Confirm design gates before dependent implementation.

```mermaid
flowchart TD
  W0[W0 Foundation fixes] --> W1[W1 Profile UC01]
  W1 --> W2[W2 Availability UC02]
  W1 --> W3[W3 Courses UC03]
  W3 --> W4[W4 Tasks UC04]
  W2 --> W5[W5 Plan persistence + validator]
  W4 --> W5
  W5 --> W6[W6 Generate/review/apply UC05/06]
  W6 --> W7[W7 Manual edit + pin UC07]
  W6 --> W8[W8 Check-in UC08]
  W7 --> W9[W9 Replan UC09]
  W8 --> W9
  W6 --> W10[W10 Explanation UC10]
  W9 --> W11[W11 E2E and comparative evaluation]
  W10 --> W11
  W0 --> FE0[FE auth + shell]
  W1 --> FE1[FE profile/availability/course/task]
  FE0 --> FE1
  FE1 --> FE2[FE planner/calendar/check-in/replan]
  W6 --> FE2
  FE2 --> W11
```

| WP | Deliverables / acceptance | Dependencies |
|---|---|---|
| W0 | Fix test datasource guard: provision isolated MySQL or Testcontainers; enforce actual datasource before destructive fixture cleanup, test override failure. Root README, synchronize verification docs, optional flatten BE/EduMate/EduMate path (coordinate CI). Keep existing tests green; rate limits deployment gate. | none |
| W1 | V3 StudentProfile, owner guard/inputVersion, profile CRUD/preferences validation, profile screen. Test unauthorized ID, bounds, one per user, stale update. | W0,D-01/02 |
| W2 | V4 busy blocks, recurrence, confirmed overlap audit, interval math, computed slots, calendar UI. Test adjacency, overlap, midnight, weekly/one-off, sleep. | W1,D-02/05/10 |
| W3 | Course CRUD/color/archive impact; migration V5 part 1; ownership tests. Course archive linked tasks finalized W4. | W1,D-09 |
| W4 | AcademicTask CRUD/importance/effort/status/archive, V5 part 2 (or distinct coordinated migration), task screen, optional estimate spike. No planned allocation changes effort. | W3,D-03/04/06/09/11 |
| W5 | Plan container, immutable revision/sessions, audit extension, pointer lifecycle, pure constraint validator, fallback heuristic, plan query. Test ownership and all BR independently. | W2,W4,D-05/06/07 |
| W6 | W6.1 documentation; W6.2 core refactor; W6.3 deterministic, workflow and single-agent; W6.4 bounded dynamic multi-agent; W6.5 initial evaluation and Gate B. Preserve worker, validation, stale protection, fallback and explicit Apply. | W5,D-08/12/14-17 |
| W7 | Manual add/move/retask/remove/pin, conflict confirmation and append-only audit, active/draft revision history, calendar editor. | W6,D-05/09/10 |
| W8 | Check-in transactional ledger and progress summary, idempotency, UI. Verify completed/partial/missed, no double deduction, concurrency. | W6,D-04/09 |
| W9 | Reuse the strategy interface for replan from cutoff, protected past/pin, diff, explicit Apply, stale check-ins & availability changes, suggestions if ≥2 missed or new exception. | W7,W8,D-05/06 |
| W10 | Fact-validated reasons & Vietnamese explanations, optional weekly summary, FE popup. Build reason facts from W5 onward. | W6,D-07 |
| W11 | Full user journey, reproducible eval corpus, benchmark against NFR, comparative evaluation and offline fallback demo, evidence matrix. | all core WPs |

## Working agreement

- Coordinator owns shared schema migration number sequence and API contract; if W3/W4 parallel, distinct migrations must be ordered after dependencies, never duplicate V5. Split W2/W3 only after profile contract; W7/W8 can parallel if both share owner lock and revision/check-in port design (merge order and integration test required). FE shell can proceed independently; mock API generated from approved contract, no business logic divergence.
- Each PR includes only assigned module/migration/tests; no edits to approved requirements unless owner explicitly approves. Keep Checkstyle main/test, PMD main/test, JaCoCo report and integration tests. Add coverage threshold only after agreement; don't suppress checks to pass. Test DB cleanup must be updated for new FKs, prefer isolated disposable DB.
- PR description: UC/FR/BR coverage, schema delta, contract delta, screenshots for FE, test/eval commands, evidence, failure cases, decisions/blockers. Include source commit SHA and CI link.
- Release gate A: W0 + W1–W4 stable, owner scoping verified. Gate B v2.0 requires no invalid publication, explicit Apply, stale and ownership protection, validated fallback, four genuine strategies, dynamic delegation, bounded parallel execution, global deadline, safe partial rescue, provider capability evidence, privacy, provenance, initial comparative corpus and full regression/E2E. W6 v1 evidence is historical and does not establish v2.0 PASS. Gate C: W7–W10 lifecycle + progress + replan. Gate D: W11 all MUST and NFR evidence; SHOULD omissions documented. Do not count boilerplate tests as UC evals.

## Effort budget (planning assumption, not deadline forecast)

Original requirements allow 130–195 hours over 13 weeks; the owner reports six days remain across W6-W11. Proposed effort weights: W0 5%, W1–W4 25%, W5 15%, W6 20%, W7–W9 20%, W10 5%, W11 10%. Implement thin vertical slices; avoid premature optimization or frontend pixel polish before core flow. If time limited, defer SHOULD (ad-hoc availability, progress dashboard, automatic suggestions, weekly summary) only with explicit owner approval; pin and all MUST remain. Manual entry MVP; UIT official API remains unresolved; no scraping.

## W6 v2.0 scope and timebox

The four strategies share domain rules and verifier (D-14-D-17). Multi-agent uses dynamic Supervisor delegation to Planner and optional Critic, sequential or parallel with at most two simultaneous subagents; only Planner creates or changes allocations. The accepted-at 55s compute and 60s execution deadlines include queue time. Rescue selects a verified candidate as PARTIAL; otherwise validated fallback or safe failure applies. Actual provider capability and parallel overlap require evidence.

The remaining six-day schedule is an aggressive planning assumption, not a commitment: W6 should occupy approximately 1.5-2 days; W7-W10 retain core use cases and W11 completes comparative evaluation. Local operation is sufficient; production deployment is not required. Report unfinished MUST rather than silently cutting scope. Gate B v2.0 remains NOT VERIFIED until evidence is available.

Suggested sequence, subject to actual progress: day 1 documentation, baselines and single-agent; day 2 multi-agent and W6 regression; day 3 W7/W8; day 4 W9/W10; day 5 W11 evaluation and fixes; day 6 final regression, report and demo. Escalate schedule risk rather than removing SINGLE_AGENT, parallel execution or another MUST without owner approval.
