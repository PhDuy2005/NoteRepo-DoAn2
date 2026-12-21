# Evidence

[Index](../W6-jsonl-tracing.md). Initial state: W6 had planning provider and validation tests but no W6 trajectory consumer. The [historical W6 report](../W6-generation/test-plan-report.md) contains earlier provider cases; they are not new trace runs. See [test report](test-plan-report.md) for current commands and outcomes.
## Changed files and rationale

- `BE/EduMate/EduMate/src/main/java/.../planning/trace/`: context, allowlisted recorder, versions and verifier rule evidence.
- `.../planning/provider/PlanningProvider.java`, `PlanningModelTracer.java`, `PlanningProviderConfiguration.java`: instrument model boundary, preserve provider configuration and calls.
- `.../planning/engine/PlanningEngine.java`, `.../service/PlanningWorker.java`, `PlanningWorkerTransactions.java`: propagate run context and record actual validation decisions.
- `BE/EduMate/EduMate/.env.example`, `.gitignore`, `src/main/resources/application.yml`: opt-in storage configuration and generated-data exclusion.
- `.../src/test/.../planning/trace/TraceRecorderTests.java`, `.../provider/PlanningProviderTraceTest.java`, `PlanningProviderTransportDeadlineTest.java`, `PlanningProviderCorpusTest.java`, `.../service/PlanningWorkerDeadlineTest.java`: privacy, concurrency, loopback model, timeout, case ID and regression checks.
- This note index, six linked documents and [sanitized sample](sample-loopback.jsonl): report current results, limitations and executable evidence. The untracked task prompt pre-existed this work.
