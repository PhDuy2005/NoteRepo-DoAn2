# Test Plan / Report

[Index](../W6-jsonl-tracing.md).

## Test Plan

Run isolated HEAD baseline and current targeted corpus/fallback tests, trace tests, full backend tests, PMD and Checkstyle. Record skipped provider/integration cases; preserve prior baseline artifacts. Compare only equivalent scenarios and configurations.

## Test Report

- **PASS (baseline fallback)**: isolated `git archive HEAD` under `.tmp/trace-baseline-20261219/BE/EduMate/EduMate`; `.\gradlew.bat test --no-daemon --console=plain --tests '*PlanningProviderCorpusTest' --tests '*PlanningFallbackRegressionTest'`: fallback 4 tests, 0 failures, 0 skipped. Corpus 1 test skipped because `W6_CORPUS_PROVIDER` was unset; no provider calls made. XML in isolated `build/test-results/test/`.
- **FAIL (intermediate, not baseline)**: same command in active checkout failed `compileJava` because an in-progress trace source contained a UTF-8 BOM. This was concurrent development and does not characterize HEAD baseline.
- **NOT RUN (intermediate)**: an early check was intentionally interrupted because another agent was running Gradle and source changes were ongoing. See later integrated checks below.
- Historical results in [W6 report](../W6-generation/test-plan-report.md) are distinct from the current provider measurements below.

## Requested test scenarios

The detailed scenario matrix below records supported and unavailable evidence; nonexistent tool calls are not fabricated.
## Current bounded provider measurements

On 2026-12-19 the existing corpus runner executed three samples each with local Ollama `qwen3:4b-instruct`, rules v1, 12-second deadline, and opt-in metadata tracing. Command: set `W6_CORPUS_PROVIDER=ollama`, `OLLAMA_BASE_URL=http://127.0.0.1:11435`, `OLLAMA_MODEL=qwen3:4b-instruct`, `W6_CORPUS_TRACE_DIRECTORY` to a dedicated empty workspace directory, then `.\gradlew.bat test --no-daemon --console=plain --rerun-tasks --tests '*PlanningProviderCorpusTest'`. Process completed; the test is a measurement harness, not an acceptance assertion. Metadata: `.tmp/w6-trace-corpus-20261219-results.xml` and nine JSONL files in `.tmp/w6-trace-corpus-20261219/`.

| Scenario | elapsed ms for samples 0, 1, 2 | AI / fallback | Historical W6 2026-12-17 |
|---|---|---|---|
| normal | 14003, 12029, 9194 | 1 / 2 | fallback 3/3 |
| overload | 9968, 9933, 2699 | 0 / 3 | fallback 3/3 |
| failure | 396, 345, 692 | 0 / 3 | fallback 3/3 |

Two normal calls exceeded the configured 12,000 ms deadline. The provenance count changed in normal; nondeterministic local model execution and differing runtime conditions mean causality and behavior regression are **NOT VERIFIED**. Historical report did not provide comparable per-sample Ollama durations. These timings are provider-call measurements, not end-to-end latency; the output contains no prompt/response evidence to assess content divergence or scenario pass thresholds. Case-level all-repeats stability is **NOT VERIFIED**. Failures of snapshot/tool trajectory checks cannot be evaluated without evidence.

Fresh clean-HEAD comparator, same local Ollama model, scenario inputs, three repetitions and 12-second budget, run after the current corpus from isolated `.tmp/trace-baseline-20261219/BE/EduMate/EduMate` with the same command and provider environment, without trace instrumentation:

| Scenario | HEAD ms samples 0, 1, 2 | HEAD AI / fallback | Current AI / fallback | Observation |
|---|---|---|---|---|
| normal | 3351, 514, 516 | 3 / 0 | 1 / 2 | Two additional fallbacks; two current calls over budget |
| overload | 6374, 7646, 6193 | 0 / 3 | 0 / 3 | Same provenance counts; durations varied |
| failure | 22, 29, 26 | 0 / 3 | 0 / 3 | Same provenance counts; durations varied |

Baseline XML: `.tmp/trace-baseline-20261219/BE/EduMate/EduMate/build/test-results/test/TEST-com.uit.se.doan2.edumate.planning.provider.PlanningProviderCorpusTest.xml`. Run order, warmup and machine load differ; three samples cannot determine whether tracing caused the difference. This is a material observed regression signal, not an asserted causal diagnosis or acceptance verdict. No case-level content evaluation or first meaningful content divergence is available.

Trace inspection shows the two normal fallback samples spent 12013 ms and 12948 ms in the PROFILE call before timeout; the successful sample reported PROFILE 8655 ms, PLANNING 371 ms and REVIEW 126 ms. These span durations are measured at the model boundary before persistence; they locate the delay in provider calls, but do not establish root cause or quantify trace overhead.

## Integrated checks and intermediate failures

- **FAIL** `.\gradlew.bat check --no-daemon --console=plain` without a safe `DB_URL`: 243 tests, 102 failed, 5 skipped; integration tests reject an unspecified database as `Unsafe database`. Checkstyle also failed on new code. This is an invalid integration environment, not a passing run.
- **FAIL** same check with guarded local `127.0.0.1:13377/edumate_test` and workspace temp: 243 tests, 1 failed, 5 skipped. `PlanningWorkerIntegrationTest.staleInputDoesNotPublishAndExpiredLeaseCannotWin` expected `2026-12-16T10:00:33Z`, observed `03:00:33Z` under local Asia/Bangkok JVM. Checkstyle reported 11 main and 25 test violations before fixes.
- **PASS (test task)** `JAVA_TOOL_OPTIONS=-Djava.io.tmpdir=D:\CodeLearning\NoteRepo\.tmp\trace-junit -Duser.timezone=UTC`, guarded isolated DB settings loaded silently from `.env.w6-verification`, `.\gradlew.bat check pmdMain pmdTest --no-daemon --console=plain`: test task 244 tests, 0 failed, 5 skipped; check failed because of one 121-character test line, later fixed. UTC is a fixture configuration change; no assertion was weakened.
- **PASS / FAIL** `.\gradlew.bat checkstyleMain checkstyleTest pmdMain pmdTest --continue --no-daemon --console=plain` with the same JVM settings: Checkstyle main and test passed; PMD main failed 7 findings, test failed 2 findings. Those findings were fixed; the later final check below passed both PMD tasks.

## Scenario evidence matrix

| ID | Status | Evidence / limit |
|---|---|---|
| T01 | PASS | `TraceRecorderTests` parses concurrent JSONL lines. |
| T02 | PASS | `TraceRecorderTests` asserts required common fields and types; withheld span content remains a separate limitation. |
| T03 | PASS | Controlled provider test links emitted spans under one context. |
| T04 | PASS | Recorder concurrency test checks unique increasing seq. |
| T05 | PASS | Loopback HTTP provider test records actual calls. |
| T06 | PASS | `PlanningProviderTransportDeadlineTest` checks failed HTTP call with unknown token usage. |
| T07 | NOT VERIFIED | No W6 model tool-call boundary. |
| T08 | NOT VERIFIED | No W6 model tool-call boundary. |
| T09 | NOT VERIFIED | No W6 write tool; no fabricated snapshot. |
| T10 | NOT VERIFIED | No W6 write tool; lost response scenario not exercised. |
| T11 | PASS | Controlled loopback trace shows attempts 1 and 2. |
| T12 | PARTIAL / NOT VERIFIED | Actual pass and fail verifier invocations emit spans in `PlanningProviderTraceTest`; individual seen/expected values remain unavailable. |
| T13 | NOT VERIFIED | No demonstrated repair and subsequent re-verification. |
| T14 | PASS | Nine opt-in live corpus traces carry allowlisted scenario case IDs. |
| T15 | NOT VERIFIED | Prompt hash/model recorded when available; skill absent, actual model aliases cannot be independently resolved. |
| T16 | PASS | Recorder test checks independent contexts under concurrency; full multi-process behavior is not asserted. |
| T17 | PASS | Concurrent per-run writer test checks line count and seq. |
| T18 | NOT VERIFIED | Allowlist prevents arbitrary fields; complete recursive redaction of withheld payloads is not implemented. |
| T19 | NOT VERIFIED | Failed-event test preserves an earlier span; abrupt process termination not exercised. |
| T20 | NOT VERIFIED | Metadata reconstruction demonstrated; content and tool trajectory checks cannot be assessed. |
| T21 | NOT VERIFIED | No snapshot provider exists for a model write tool. |
| T22 | PASS | Recorder test verifies failure count and fail-open behavior. |
| T23 | NOT VERIFIED | Final full suite passed; normal-corpus provenance variance remains unexplained, and tests cannot prove all behavior unchanged. |

- **PASS** final `.\gradlew.bat check --continue --no-daemon --console=plain`, with guarded local test DB and `JAVA_TOOL_OPTIONS=-Djava.io.tmpdir=D:\CodeLearning\NoteRepo\.tmp\trace-junit -Duser.timezone=UTC`: 246 tests, 0 failures, 5 skipped; Checkstyle main/test and PMD main/test passed. The skipped checks are opt-in provider corpus and provider live test, plus three dedicated migration upgrade catalog tests. XML snapshot: `.tmp/w6-trace-final-test-results/`. These skipped checks are NOT RUN by this gate, not passes.

A further **trace-disabled diagnostic** on the final current code used the same local model, fixtures, 3×3 corpus and budget, with `W6_CORPUS_TRACE_DIRECTORY` unset. `.\gradlew.bat test --no-daemon --console=plain --rerun-tasks --tests '*PlanningProviderCorpusTest'` completed; XML `.tmp/w6-trace-disabled-diagnostic.xml`. Normal: 11687/515/504 ms, AI 3/3; overload: 10048/6402/7630 ms, fallback 3/3; failure: 40/24/35 ms, fallback 3/3. This additional untraced run shows another distribution but does not isolate tracing overhead; samples are sequential and small. Corpus output records provenance and timings, not per-case assertions or model-content evaluation.

A final-code **trace-on repeat** immediately followed the trace-off diagnostic, with the same bounded local corpus and a fresh trace directory. Command was the same, with `W6_CORPUS_TRACE_DIRECTORY=D:\CodeLearning\NoteRepo\.tmp\w6-trace-corpus-final-20261219`. Normal: 4191/515/470 ms, AI 2/3 and fallback 1/3; overload: 8118/9384/9501 ms, fallback 3/3; failure: 22/35/50 ms, fallback 3/3. XML `.tmp/w6-trace-final-enabled.xml`; nine new JSONL files in the named directory. The earlier over-12-second normal excursions did not recur. Normal provenance remains variable between sequential trace-off and trace-on samples, without enough evidence to identify causality or a first content divergence.

- **PASS (follow-up test-only change)**: with workspace temporary directory in `JAVA_TOOL_OPTIONS`, `gradlew.bat test --tests '*TraceRecorderTests' checkstyleTest pmdTest --offline`. The prior full production gate remains recorded above; this focused run verifies the additional common-field assertions.

### Follow-up after the local Generate trace

- **PASS** `.\gradlew.bat check --continue --no-daemon --console=plain --offline` with the isolated local MySQL `edumate_test` database and `JAVA_TOOL_OPTIONS=-Djava.io.tmpdir=D:\CodeLearning\NoteRepo\.tmp\trace-junit -Duser.timezone=UTC`. Gradle reported a successful build, including Checkstyle and PMD. The XML in `BE/EduMate/EduMate/build/test-results/test/` recorded 241 passed, zero failed, and five skipped.
- **PASS** The recorder test forces a store failure and checks the trace UUID, attempted sequence, stage, and exception class in the log. It also checks that the local path stays out of the log and that the failed context suppresses further recording. The loopback provider test checks that the initial attempt and retry retain attempt numbers 1 and 2 in JSONL.
- **PASS** `git check-ignore -v -- local-data/operational-traces/43a73f74-8131-41c9-8058-1ae0901bf70a.jsonl` matched the existing root `local-data/` rule.
- **NOT RUN** A new Generate with the live provider after this change, the opt-in corpus, and the three dedicated migration upgrade checks. The error that ended the earlier local trace remains unclassified.
