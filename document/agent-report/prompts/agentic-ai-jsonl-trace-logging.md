# Task: Refactor Agentic AI Logging to Standardized JSONL Trace Logging

## 1. Objective

Review the existing codebase and refactor the current agent logging implementation into a standardized, structured JSONL trace logging system.

The implementation must follow the trace logging requirements described in the course material:

**Reference:** [Buổi 9 – Verification và Evaluation](https://pub.nndkhoa9.win/agentic-ai-engineering/d09-verification-evaluation/agent-dat-lich.html)

Pay particular attention to:

- Section 3: Trace.
- Section 7: Verifier.
- Section 9: Repeated evaluation.
- Section 11: Trajectory evaluation.
- Section 12: Regression.

Treat the course material as the primary specification. Do not introduce an alternative logging schema that conflicts with it.

## 2. Codebase assessment

Before implementation:

- Read the repository instructions, including `AGENTS.md` and relevant documentation.
- Identify the current agent architecture, orchestration flow, model invocation layer, tool execution layer, verifier and evaluation infrastructure.
- Locate all existing logging and tracing implementations.
- Identify all execution paths that invoke LLMs, tools, skills and verifiers.
- Identify read-only tools and tools that modify persistent or external state.
- Identify existing evaluation consumers and compatibility requirements.
- Determine which trace fields are missing, inconsistent, duplicated or incorrectly populated.

Reuse existing abstractions where possible. Do not create a parallel tracing infrastructure if an existing one can be refactored.

Proceed with implementation after completing the assessment.

## 3. Required JSONL trace schema

Each span must be serialized as exactly one valid JSON object per line.

Use UTF-8 encoding.

### 3.1. Common fields

Every span must contain:

| Field | Type | Requirement |
|---|---|---|
| `run_id` | string | Unique execution identifier |
| `seq` | integer | Monotonically increasing sequence within a run |
| `ts` | string | ISO 8601 timestamp with timezone |
| `type` | string | Span type |
| `versions` | object | Execution component versions |
| `case_id` | string or null | Required for evaluation runs |

The `versions` object must contain:

```json
{
  "prompt": "prompt-version",
  "skill": "skill-version",
  "model": "actual-model-identifier"
}
```

Populate these values from actual runtime configuration, version identifiers or deterministic content hashes.

Do not hardcode placeholder versions. If a component is not applicable, represent that explicitly and document the convention.

Additional fields such as `agent_id`, `span_id`, `parent_span_id` and `schema_version` may be added if justified by the existing architecture. However, they must not replace the required fields.

### 3.2. Model call span

```json
{
  "run_id": "run-001",
  "case_id": null,
  "seq": 1,
  "ts": "2026-12-19T09:00:00.000+07:00",
  "type": "model_call",
  "input": {},
  "output": {},
  "tokens_in": 850,
  "tokens_out": 125,
  "duration_ms": 1200,
  "error": null,
  "versions": {
    "prompt": "p01",
    "skill": "s01",
    "model": "model-id"
  }
}
```

Requirements:

- Capture actual model inputs and outputs, including messages and structured tool calls, subject to sensitive-data redaction.
- Capture token usage from the provider response.
- Use `null` when token usage is unavailable; do not fabricate token counts or represent unknown usage as zero.
- Measure elapsed time using a monotonic clock.
- Record failed calls, exceptions, timeouts and retries.
- For streaming responses, capture the assembled output and available usage metadata, including partial output when execution fails.
- Record every actual model invocation, including calls made by sub-agents, repair flows and evaluator components where applicable.
- Do not record private chain-of-thought or inaccessible model internals.

### 3.3. Read-only tool call span

```json
{
  "run_id": "run-001",
  "case_id": null,
  "seq": 2,
  "ts": "2026-12-19T09:00:01.200+07:00",
  "type": "tool_call",
  "tool": "example_read_tool",
  "args": {},
  "result": {},
  "error": null,
  "duration_ms": 120,
  "versions": {
    "prompt": "p01",
    "skill": "s01",
    "model": "model-id"
  }
}
```

Requirements:

- Capture the actual tool name.
- Capture the complete tool arguments and returned result after mandatory redaction.
- Do not replace tool results with summaries that remove evidence needed for evaluation.
- Record validation failures, exceptions and timeouts.
- Preserve the original tool return value and exception semantics.

### 3.4. State-changing tool call span

```json
{
  "run_id": "run-001",
  "case_id": null,
  "seq": 3,
  "ts": "2026-12-19T09:00:01.320+07:00",
  "type": "tool_call",
  "tool": "example_write_tool",
  "args": {},
  "result": null,
  "error": "TIMEOUT",
  "state_before": {},
  "state_after": {},
  "duration_ms": 3000,
  "versions": {
    "prompt": "p01",
    "skill": "s01",
    "model": "model-id"
  }
}
```

For every tool that modifies persistent or external state:

- Capture the relevant authoritative state before execution.
- Capture the relevant authoritative state after execution.
- Attempt to capture `state_after` even when the tool throws an exception or reports a timeout.
- Restrict snapshots to resources affected by the operation.
- Ensure snapshots are independent values rather than references to mutable objects.
- Read actual committed state where applicable; do not mistake uncommitted changes for persisted results.
- Do not infer state changes solely from the tool response.
- Clearly distinguish an empty state from an unavailable or failed snapshot.
- Do not fabricate state snapshots when the underlying state cannot be accessed.

Explicitly support the scenario where a write operation succeeds but its response is lost or reports a timeout.

### 3.5. Verifier span

```json
{
  "run_id": "run-001",
  "case_id": null,
  "seq": 4,
  "ts": "2026-12-19T09:00:05.000+07:00",
  "type": "verifier",
  "attempt": 1,
  "passed": false,
  "failures": [
    {
      "dod": "D1",
      "seen": "actual value",
      "expected": "expected value"
    }
  ],
  "decision": "repair",
  "duration_ms": 50,
  "versions": {
    "prompt": "p01",
    "skill": "s01",
    "model": "model-id"
  }
}
```

Requirements:

- Record every verifier invocation, including subsequent verification after repair.
- Capture individual failed Definition of Done conditions.
- Capture actual values and expected values.
- Capture the actual decision made by the application.
- Preserve the existing verifier and repair behavior.

Example decisions:

- `send_answer`
- `repair`
- `ask_clarification`
- `report_failure`

Adapt additional decision values to the existing application requirements and document them.

If an execution path does not currently have a verifier, explicitly report the gap. Do not generate fake verifier spans or mark unverified behavior as passed.

## 4. Architecture requirements

Introduce or refactor a centralized tracing abstraction with responsibilities equivalent to:

- `TraceContext`
- `TraceRecorder`
- `TraceSpan`
- `ModelCallTracer`
- `ToolCallTracer`
- `VerifierTracer`
- `StateSnapshotProvider`
- `TraceRedactor`
- `JsonlTraceSink`

These are conceptual responsibilities, not mandatory class or file names.

Adapt naming, package structure and implementation patterns to the existing codebase.

### 4.1. Trace context

The trace context must manage:

- `run_id`
- `case_id`
- Sequence allocation
- Component versions
- Parent-child execution relationships where applicable

Propagate the same run context throughout the entire execution, including asynchronous tasks, nested calls, sub-agents, retries and repair operations.

Concurrent executions must not leak or overwrite each other's context.

For parallel operations, ensure sequence identifiers are allocated atomically. Document the ordering semantics and preserve enough information to reconstruct dependencies without falsely representing parallel calls as sequential.

### 4.2. Instrumentation

Instrument the actual execution boundaries rather than manually inserting inconsistent logging statements into individual business functions.

The intended execution flow is:

```text
Request / Evaluation Case
        |
        v
Initialize Trace Context
        |
        v
Agent / Orchestrator
        |
        +--> Model Call Wrapper
        |
        +--> Tool Call Wrapper
        |       |
        |       +--> State Snapshot Provider
        |
        +--> Verifier Wrapper
        |
        v
Trace Recorder
        |
        v
Redaction / Serialization
        |
        v
JSONL Trace Sink
        |
        v
Verification / Evaluation / Regression
```

Trace records must originate from actual application execution.

Never ask the LLM to reconstruct or invent its execution history.

### 4.3. JSONL persistence

Use a configurable trace storage directory.

Prefer a per-run file structure unless the existing architecture provides a justified alternative:

```text
traces/
├── runtime/
│   └── <run_id>.jsonl
└── evaluation/
    └── <eval_run_id>/
        └── <run_id>.jsonl
```

Requirements:

- Append spans during execution rather than buffering the entire run until completion.
- Ensure concurrent writes cannot corrupt JSONL records.
- Ensure each line can be parsed independently.
- Preserve already-recorded spans if execution terminates unexpectedly.
- Flush and close resources appropriately.
- Provide a configurable retention mechanism or reuse an existing one.
- Exclude generated runtime traces from Git.
- Preserve existing application logs for infrastructure and operational debugging.

Do not silently discard trace persistence failures. Define and test the failure policy, especially when verification depends on trace completeness.

## 5. Security and privacy

Apply redaction before persisting trace records.

Protect at least:

- API keys.
- Passwords.
- Access and refresh tokens.
- Authorization headers.
- Session credentials.
- Database credentials.
- Sensitive personal information.

Redaction must apply recursively to model inputs, model outputs, tool arguments, tool results, errors and state snapshots.

Use redaction or stable pseudonymous identifiers that preserve evidence necessary for evaluation whenever possible.

If a redaction decision makes a verification or evaluation criterion impossible to check, explicitly report the missing evidence.

Trace files must not bypass existing authorization, data deletion or retention policies.

Do not expose raw traces through public endpoints.

## 6. Evaluation and regression compatibility

The updated trace implementation must support:

- Grouping spans by `run_id`.
- Reconstructing trajectories using `seq`.
- Grouping evaluation runs by `case_id`.
- Comparing repeated executions of the same evaluation case.
- Identifying the first meaningful divergence between two trajectories.
- Checking required tool invocations and their ordering.
- Detecting forbidden or redundant tool invocations.
- Inspecting actual tool arguments and results.
- Detecting unintended side effects.
- Inspecting verifier outcomes.
- Comparing prompt, skill and model versions between runs.

Review the existing evaluation consumers and update them where necessary.

Do not weaken evaluation assertions, modify expected outcomes merely to make tests pass, or replace deterministic checks with LLM judgments unnecessarily.

Do not report a criterion as `PASS` if the required evidence is missing. Use the existing equivalent of `NOT_VERIFIED` or explicitly report insufficient evidence.

Preserve the existing evaluation dataset and baseline artifacts.

## 7. Scope restrictions

This task focuses on trace logging correctness and integration.

- Preserve existing business logic and API contracts.
- Preserve existing prompts, skills and agent behavior unless a change is strictly necessary for trace integration.
- Preserve authentication and authorization behavior.
- Preserve existing Human-in-the-loop workflows.
- Preserve existing verifier and evaluation semantics.
- Avoid unrelated refactoring.
- Avoid unnecessary dependencies.
- Do not introduce a new observability platform solely for this task.
- Do not use JSONL as the source of truth for business state.
- Do not modify historical trace artifacts to make them appear compliant.
- Do not remove existing useful logging without justification.
- Do not suppress exceptions or alter tool execution results to simplify logging.

If a specification conflict or missing architectural prerequisite is discovered, implement the safe and compatible portion and report the remaining issue explicitly.

## 8. Testing requirements

Add or update automated tests covering at least:

| ID | Test scenario |
|---|---|
| T01 | Every JSONL line is independently parseable |
| T02 | All required common fields are present |
| T03 | Run IDs are propagated correctly |
| T04 | Sequence numbers are unique and monotonically allocated |
| T05 | Successful model invocation is recorded |
| T06 | Failed model invocation is recorded |
| T07 | Successful read-only tool invocation is recorded |
| T08 | Failed tool invocation is recorded |
| T09 | Write tool records before and after state |
| T10 | Write operation succeeds but returns timeout |
| T11 | Retried operations produce separate spans |
| T12 | Verifier pass and failure are recorded |
| T13 | Repair and re-verification remain correlated |
| T14 | Evaluation case IDs are propagated |
| T15 | Actual component versions are recorded |
| T16 | Concurrent runs remain isolated |
| T17 | Concurrent writes do not corrupt JSONL |
| T18 | Sensitive data is recursively redacted |
| T19 | Partial traces survive execution failure |
| T20 | Trace reconstruction and trajectory checks work |
| T21 | Unavailable snapshots are represented explicitly |
| T22 | Trace persistence failure follows the documented policy |
| T23 | Existing business behavior remains unchanged |

Use deterministic mocks or controlled fixtures for failure scenarios.

Run:

1. Targeted unit tests.
2. Relevant integration tests.
3. Existing full test suite.
4. Configured linting and static analysis checks.
5. Existing agent evaluation and regression suites.

For Java modules, run PMD and Checkstyle if configured in the repository.

For live-model evaluation, reuse existing runner configuration, evaluation cases, repetition count and thresholds. Do not incur unbounded API costs.

If any test cannot run because of unavailable credentials, infrastructure or dependencies, report it as `NOT RUN` with the exact reason.

## 9. Documentation

Create or update the existing tracing documentation to cover:

- Architecture and execution flow.
- JSONL common schema.
- Span-specific schemas.
- Required and optional fields.
- Trace context propagation.
- Sequence and concurrency semantics.
- Read-only and state-changing tool classification.
- State snapshot semantics.
- Redaction policy.
- Version tracking.
- Storage and retention configuration.
- Trace failure handling.
- Instructions for inspecting and reconstructing traces.
- Integration with verification and evaluation.
- Known limitations.

Include at least one sanitized, complete JSONL trace generated by an actual automated test or execution.

The example must include model calls, tool calls, a state-changing operation and verifier output where those components exist.

Clearly distinguish actual execution evidence from synthetic fixtures.

## 10. Acceptance criteria

The task is complete when:

- [ ] Actual agent execution produces valid JSONL traces.
- [ ] The schema conforms to the course material.
- [ ] All model and tool execution paths are instrumented.
- [ ] Every state-changing tool has relevant state evidence or an explicitly documented limitation.
- [ ] Failed operations and retries are traceable.
- [ ] Verifier outcomes and decisions are recorded where verifiers exist.
- [ ] Evaluation runs include `case_id`.
- [ ] Version metadata reflects actual runtime components.
- [ ] Trajectories can be reconstructed reliably.
- [ ] Concurrent execution does not corrupt traces.
- [ ] Sensitive data is protected.
- [ ] Existing business behavior and API contracts remain intact.
- [ ] Relevant tests and static analysis pass.
- [ ] Existing evaluation consumers remain functional.
- [ ] Documentation and execution evidence are provided.
- [ ] No unsupported claims of successful verification are made.

## 11. Final implementation report

After implementation, provide a structured report containing:

### A. Initial findings

Describe the previous implementation, missing fields, uncovered execution paths and inconsistencies.

### B. Architecture changes

Explain the updated tracing architecture and key design decisions.

### C. Changed files

| File | Change | Reason |
|---|---|---|

### D. Specification compliance

Map each requirement in Section 3 of the course material to its implementation location and corresponding test evidence.

### E. Verification results

| Check | Command | Status | Evidence |
|---|---|---|---|

Use `PASS`, `FAIL`, `NOT RUN` or `NOT VERIFIED` as appropriate.

### F. Regression results

Compare baseline and current results by metric and evaluation case. Explicitly identify regressions rather than reporting only aggregate pass rates.

### G. Sample trace

Provide the path to an actual generated JSONL trace and demonstrate how its spans reconstruct the execution trajectory.

### H. Remaining limitations

List unresolved findings, architectural gaps, compatibility risks and any assumptions introduced.

Do not claim completion solely because the project builds or because the generated JSONL file is syntactically valid.

The primary success criterion is whether the trace provides trustworthy and sufficient evidence for verification, trajectory evaluation and regression testing.

Implement the changes, run the available checks and provide the final report. Do not stop after producing an implementation plan.