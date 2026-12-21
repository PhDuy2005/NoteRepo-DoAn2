# Acceptance Criteria

[Index](../W6-jsonl-tracing.md). Overall **NOT VERIFIED** against the full task. Corpus traces carry fixed scenario case IDs and available version metadata. Model input/output and detailed verifier values are withheld, so requested content trajectory comparisons cannot be proven. Tool snapshots are not fabricated. D-13 remains open; operational retention is not public deployment approval. See [test report](test-plan-report.md) for scenario status.
## Course material compliance

| Section | Requirement | Status and evidence |
|---|---|---|
| [3 Trace](https://pub.nndkhoa9.win/agentic-ai-engineering/d09-verification-evaluation/agent-dat-lich.html#s3) | Runtime JSONL events; input/output, versions, tool and state evidence | **NOT VERIFIED**: metadata-only design omits requested payloads and state; see design. |
| [7 Verifier](https://pub.nndkhoa9.win/agentic-ai-engineering/d09-verification-evaluation/agent-dat-lich.html#s7) | Conditions, seen/expected, decision, repair and independent state | **NOT VERIFIED**: rule codes are recorded for actual validation failures; seen/expected values and independent state checks remain unavailable. |
| [9 Repeated evaluation](https://pub.nndkhoa9.win/agentic-ai-engineering/d09-verification-evaluation/agent-dat-lich.html#s9) | Declared k/threshold, per-case repeat and first divergence | **NOT VERIFIED**: three repetitions per corpus case produced case-tagged traces and provenance/timings; threshold-based case stability and first content divergence remain unavailable. |
| [11 Trajectory evaluation](https://pub.nndkhoa9.win/agentic-ai-engineering/d09-verification-evaluation/agent-dat-lich.html#s11) | Required, forbidden and redundant steps with args and ordering | **NOT VERIFIED**: metadata insufficient; no invented tools. |
| [12 Regression](https://pub.nndkhoa9.win/agentic-ai-engineering/d09-verification-evaluation/agent-dat-lich.html#s12) | Same cases, baseline/current delta and versions | **NOT VERIFIED**: HEAD and current corpus provenance/timings are compared per scenario; content-level correctness and causality are not established. |
