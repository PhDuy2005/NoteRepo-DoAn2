# Acceptance Criteria

## W6.4

The W6.4 AC01–AC09 evidence boundary is recorded in the [T1–T12 report](test-plan-report.md#w64); AC09 remains NOT VERIFIED. The approved criteria are in the [W6.4 plan](../../dev-plan/W6.4-multi-agent/acceptance-criteria.md).

### Review remediation

| Criteria | Status | Evidence |
|---|---|---|
| AC01 | PASS | Frozen v2 policy acceptance, v1 incompatibility, and existing replay coverage. |
| AC02–AC03 | PASS | Native sequential feedback and parallel transport overlap, run-local reference checks, verified candidate selection, and W5 priority rejection after feedback. |
| AC04–AC05 | PASS | Shared budget, role and child limits, executor rejection, cancellation, worker cutoff and late-candidate protection. |
| AC06–AC07 | PASS | Critic failure rescues the verified candidate, empty pool falls back, and the HTTP/SSE/browser harness exercises draft publication and explicit Apply. |
| AC08 | PASS | Normalized failure reasons and receipt, trace, and loopback provider counters were checked on fixture runs. |
| AC09 | NOT VERIFIED | External provider capabilities require a separate opt-in canary. |

The PASS entries are scoped to the [remediation checks and artifacts](test-plan-report.md#w64-review-remediation).

## W6.3

[AC của kế hoạch được duyệt](../../dev-plan/W6.3-single-agent/acceptance-criteria.md) · [Test Report W6.3](test-plan-report.md#w63). Các ca red và phạm vi còn thiếu được ghi riêng trong ma trận test.

| AC | Đối chiếu checkpoint |
|---|---|
| AC01 | **PASS** với policy/replay và smoke. `PlanningRunAcceptPolicyTest`, `PlanningCommandIntegrationTest`, `PlanningWorkerIntegrationTest` và T9 đối chiếu mặc định, cấu hình đổi sau enqueue, admission, scope owner và đọc JSON cũ. |
| AC02 | **PASS** với adapter fixture. `SingleAgentNativeRoundTripTest` kiểm tra hai trình tự do model fixture chọn, ghép ID, schema, chọn candidate đầu và đúng số native request. |
| AC03 | **PASS** cho strict parsing, batch, ID thiếu/trùng, tool giả/ngoài allowlist, mã claim khác và giới hạn response/argument được kiểm thử. Tool không giữ service/repository để ghi DB hoặc Apply. `SingleAgentNativeRoundTripTest`, `SingleAgentLimitsTest`, `SingleAgentProtocolRejectionTest`. |
| AC04 | **PASS** cho verifier/priority của W5, tool facts từ snapshot phức hợp, giữ protected/reserved và cutoff, live verifier trước publish. `SingleAgentToolFactsTest`, W5 tests và các DB suite T6. |
| AC05 | **PASS**. `PlanningBudgetPlannerTest`, `PlanningWorkerDeadlineTest`, `SingleAgentLimitsTest` và regression worker/queue đối chiếu bộ đếm, cutoff, executor bận, claim và terminal. Giới hạn commit acknowledgement đã được owner ghi ở closure W6.2. |
| AC06 | **PASS** cho submit chọn đúng candidate trước cutoff, cứu candidate tốt nhất, fallback qua verifier, invalid W5 thành FAILED, và stale/mất claim không đưa draft mới. Bằng chứng gồm worker tests, DB và T9 smoke theo từng ca. |
| AC07 | **PASS** cho các ca đã chạy, gồm prompt theo policy claim, usage, trace allowlist, privacy markers và retest `read_baseline` invalid ghi `failed` với mã an toàn. Expiry trace tiếp tục best effort theo closure W6.2. |
| AC08 | **PASS** cho browser reconnect sau khi đã có run ID, đổi tuần/tài khoản, PARTIAL/FALLBACK sau reload và ACTIVE chỉ sau Apply. Regression backend/FE giữ API/SSE, replay, conflict, owner, archive, hai baseline và nguyên tắc query thuộc repository. |
| AC09 | **PENDING một phần theo kế hoạch**. OpenAI-compatible đã có round trip, đối số lỗi thật, hai request độc lập đồng thời và adapter timeout + yêu cầu kế tiếp. Chưa có telemetry nhận request, hủy phía provider, giải phóng tài nguyên và phản hồi muộn. Toàn bộ Ollama NOT RUN vì thiếu endpoint/model chạy được. Gate B v2 ở W6.5. |
| AC10 | **PASS** với fixture 12 bước, không có bước 13, chu kỳ AAA/ABAB và lần đọc lại đơn lẻ. Worker giữ đường cứu/fallback. |
| AC11 | **PASS** với deadline/lượt chung trên bốn strategy, mô phỏng cạnh tranh proposal/delegation và đóng pool. Admission mới cho MULTI_AGENT vẫn bị chặn. |

## W6.2 final closure assessment

Owner accepted the residual limitations and W6.2 closure on 2026-12-21 under [W6.2-CLOSE-01](../W6-generation.md#w62-final-closure--owner-decision). AC03 remains PARTIAL. **OWNER-ACCEPTED LIMITATION:** MySQL commit acknowledgement and lock waits are not strictly bounded. The historical-catalog procedure passed on isolated MySQL 8.4.13. The supplemental W6 opt-in migration test also passed. AC07 remains PARTIAL. **OWNER-ACCEPTED LIMITATION:** expiry trace delivery remains best effort. Prior findings and the historical assessment below remain evidence, not final-tree gate results. See the [closure test report](test-plan-report.md#w62-final-closure-test-report).

## W6.2 post-review remediation

[Báo cáo kiểm thử sau review](test-plan-report.md#w62-post-review-remediation) · [AC plan](../../dev-plan/W6.2-shared-harness/acceptance-criteria.md). Bảng baseline bên dưới được giữ nguyên như bằng chứng lịch sử.

| AC | Đánh giá hiện tại | Cơ sở và giới hạn |
|---|---|---|
| W6.2-AC01 | PASS | Strategy mặc định, từ chối strategy chưa hỗ trợ, DETERMINISTIC và provenance được kiểm tra; không triển khai strategy tương lai. |
| W6.2-AC02 | PASS | Provider, transport và full backend regression giữ contract PLANNING, verifier và repair; không có benchmark provider thật mới. |
| W6.2-AC03 | PARTIAL | Watchdog độc lập và guard/CAS trước commit được kiểm tra, kể cả lock và late completion. Không chứng minh strict wall-clock commit acknowledgement hoặc thời gian thắng lock của database. |
| W6.2-AC04 | PASS | DETERMINISTIC và WORKFLOW cứu candidate trước cutoff khi timeout/lỗi; kiểm tra cutoff, đóng pool, fallback và execution deadline. |
| W6.2-AC05 | PASS | Test policy, metadata, replay, owner isolation và migration; correlation mới không thay đổi receipt lịch sử. |
| W6.2-AC06 | PASS | Targeted và full regression kiểm tra stale, thay draft, CAS, queue, Apply, archive và FE; commit acknowledgement còn giới hạn ở AC03. |
| W6.2-AC07 | PARTIAL | Các kiểm thử trace tối thiểu hóa dữ liệu và gates đạt; upgrade V7→V8→V9→V10 đạt khi V7.1 được áp dụng trước V8/V9. Catalog cũ đã ở V9 nhưng thiếu V7.1 chưa được xử lý, nên chưa thể xác nhận mọi đường nâng cấp lịch sử; trace expiry có thể thiếu khi hàng đợi đầy hoặc tiến trình dừng. |

## W6.2

[AC được duyệt](../../dev-plan/W6.2-shared-harness/acceptance-criteria.md) · [Lệnh và kết quả kiểm thử](test-plan-report.md#w62).

| AC | Bằng chứng |
|---|---|
| W6.2-AC01 | `PlanningRunAcceptPolicyTest`, `PlanningWorkerDeadlineTest` và HTTP smoke đối chiếu cấu hình, replay, strategy chưa hỗ trợ, WORKFLOW và DETERMINISTIC với 0 model call. |
| W6.2-AC02 | `PlanningProviderTest`, `PlanningProviderTransportDeadlineTest` và HTTP smoke kiểm tra tầng PLANNING, strict schema, repair, cutoff, protected rows, alias và giới hạn bốn call. |
| W6.2-AC03 | `PlanningWorkerDeadlineTest`, `PlanningWorkerIntegrationTest` và `PlanningWorkerRaceIntegrationTest` kiểm tra 54/55 giây, candidate qua timeout, lease 60 giây, expiry và publication muộn. |
| W6.2-AC04 | Fault injection kiểm tra PARTIAL từ candidate đã đăng ký. Kiểm thử provider và HTTP smoke quan sát FALLBACK đã qua verifier. FE kiểm tra nhãn theo outcome và provenance lịch sử. |
| W6.2-AC05 | Migration, policy identity tests và HTTP smoke kiểm tra lịch sử, replay sau restart đổi strategy, owner isolation và terminal receipt có usage. |
| W6.2-AC06 | `PlanningWorkerIntegrationTest` kiểm tra stale cho SUCCESS, PARTIAL và FALLBACK. Các bài concurrency, SSE, Apply và archive đối chiếu vòng đời và receipt. |
| W6.2-AC07 | Trace tests và HTTP smoke đối chiếu allowlist, model call và usage. Báo cáo W6.2 ghi quality gates, migration riêng và kiểm tra FE. |

## W6 v1 — Kết quả lịch sử

[Index](../W6-generation.md); [planned criteria](../../dev-plan/W6-generation/acceptance-criteria.md); [final report](test-plan-report.md#final-verification---2026-12-17).

| ID | Status | Verified evidence |
|---|---|---|
| AC01 | PASS | Strict schema/alias/privacy and three-role HTTP tests; real canaries/corpora and canonical persisted AI. AI attribution requires all roles and exact validation |
| AC02 | PASS | Durable MySQL claims/lease/recovery; same-row CAS/exactly-one publication; committed input edit and expired lease rejection; real stalled HTTP socket deadline. Historical JVM recovery supplements final-source tests |
| AC03 | PASS | Final worker/validator/fault tests and canonical fresh AI/fallback; active changes only through explicit Apply |
| AC04 | PASS | Transactional Apply/discard/stale/replay/empty checks; canonical HTTP matrix/browser Apply and persisted active pointer |
| AC05 | PASS | Two-week rollback/history/pin/ongoing/replay tests, both forced edit/archive lock orderings, canonical confirmation and matching receipt/state |
| AC06 | PASS | 210 FE tests, type-check/build; coordinator review and real canonical Generate/review/Apply/archive; component/API coverage for empty/stale/errors/late responses |
| AC07 | PASS | Owner 401/foreign 404, envelope/status/If-Match, Location/no-store, replay and raw empty 204; bounded queue 429/Retry-After evidence and handler tests |
| AC08 | PASS | Provider normal/overload/failure samples for both providers, canonical terminal/UI timings, versions/config/hash and persisted provenance. Small samples are exploratory, not broad NFR proof |

Historical pre-remediation assessment: Release Gate B was reported **PASS for W6 local scope**. Current remediation status is OPEN as recorded below. No product AC is waived. Coverage combines unit, integration, source, HTTP and browser evidence at their stated scopes. W8 pin/check-in HTTP creation is unavailable; guarded integration fixtures verify those archive invariants. See the report for exact skips, fault-injection strategy and measurement limits.

## Post-review remediation acceptance - 2026-12-17

Historical checkpoint before final independent review and full regression; see the current consolidated report. F01 and F05 lifecycle changes and F06 overflow validation have targeted passing checks; coverage and runtime acceptance are not yet complete. F02/F03 concurrency and F04 frontend changes require their own final evidence. Release Gate B is not closed by the intermediate test results.

## Finding register - current remediation status

| Finding | Verified cause | Change and test mapping | Status |
|---|---|---|---|
| F01 | Ordinary Apply changed the pointer without superseding the previous ACTIVE revision. | Apply now supersedes it within the existing transaction; `secondApplySupersedesFirstActiveRevision` checks three Applies, pointer, single ACTIVE and replay. Receipt-failure rollback is covered by the transaction suite. | PASS; full backend gate and applicable opt-ins passed. |
| F02 | Receipt consistent read preceded the owner lock, allowing a stale MySQL snapshot. | Lock owner first; transaction tests force ordering for same/different payload and keys and failure rollback. | PASS; full backend gate and applicable opt-ins passed. |
| F03 | Queue count could use a snapshot established before queue lock. | Current locking read under queue lock; tests force near-capacity contention, full/replay and worker interaction. | PASS; full backend gate and applicable opt-ins passed. |
| F04 | Stale UI instructed an unavailable discard operation. | Disable actions, guide regeneration, refresh on conflict and handle refresh failure; component tests cover mock conflict, retry and regeneration. | PASS; FE gates and real browser/API scenarios passed. |
| F05 | Worker discarded the replaced draft. | Domain supersede supports DRAFT and ACTIVE; worker supersedes previous draft. Tests cover replacement, stale/failed regeneration, archive-only guard and illegal transitions. | PASS; full backend gate and applicable opt-ins passed. |
| F06 | Ordinary If-Match parsing did not catch numeric overflow; archive parser already caught it. | Map overflow to validation error; test malformed, missing, negative, leading zero, overflow and valid maximum/stale. | PASS; full backend gate and applicable opt-ins passed. |

Independent review: transaction workstream reviewed lifecycle; lifecycle workstream reviewed frontend; frontend workstream independently reviewed backend production and concurrency tests. The coordinator reviewed evidence and status. Frontend refresh failure and weak test assertions found in review were addressed. Release Gate B remains OPEN due to the existing inconsistent runtime plan.

Git checkpoint: branch `w6`, baseline `0f5d80b6bd2a7a1326a2c98f884fe78c3da19151`; no remediation commits. Changed source includes revision lifecycle, command/worker services, queue repository/service and PlannerView; test files include lifecycle, command, Apply concurrency, queue consistency and PlannerFallback. Dev-note index, acceptance, evidence, report and ADR were updated. The pre-existing untracked root `.gitignore` is preserved.
