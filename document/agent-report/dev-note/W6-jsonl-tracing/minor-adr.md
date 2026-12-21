# Minor ADR

[Index](../W6-jsonl-tracing.md).

**TRACE-01 — partial implementation; 2026-12-19.** The request asks for redacted inputs and outputs while W6-02 prohibits raw prompts and PII, and D-13 leaves retention/deletion/deployment controls open. Decision: restrict recorded data and report insufficient evaluation evidence. This is not an approved retention policy. Owner decision remains required for any expansion to payload or account-linked traces, including lifecycle and deletion guarantees. Sources: [W6 decisions](../../dev-plan/W6-generation/minor-adr.md), [decision register](../../../approved-application-docs/system-design/08-decision-register.md).

**TRACE-02 — fail-open operational tracing.** Persistence failures must be visible while preserving planner behavior. A successful plan does not prove complete tracing; evaluations requiring completeness must report insufficient evidence.