# Root Requirements — W2 QA note

[Index](../W2-availability.md) · [Plan requirements](../../dev-plan/W2-availability/requirements.md)

## Scope and authority

The implementation was reviewed against UC-02, FR-SCHEDULE-001/002/003 and the W2 plan. The work covers sleep preferences, busy blocks, availability calculation, conflict confirmation, persistence, and the weekly UI. Scheduling study sessions and re-planning remain outside this scope. This note reports evidence; it does not amend approved requirements.

## Operational requirement

The runtime must keep all persistence queries on repository interfaces, enforce owner scoping, and preserve existing profile/receipt data through migration. The implementation review found repository interfaces annotated with `@Repository`; the availability/profile services do not issue direct persistence queries. See the [report](test-plan-report.md).
