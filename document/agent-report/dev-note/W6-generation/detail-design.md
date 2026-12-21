# Detail Design

## W6.4

Implementation evidence for the approved [W6.4 design](../../dev-plan/W6.4-multi-agent/detail-design.md) is summarized in the [W6.4 report](test-plan-report.md#w64); source and test boundaries are in the [QA handoff](handoff-W6.4.md).

### Review remediation

- A completed Critic invocation requires a successful `report_critique` result. A business rejection triggers rescue. A Planner validation rejection can still be returned to Supervisor for repair.
- A validated observation issues an opaque, run-local `critiqueRef` tied to its verified candidate. Supervisor can pass both references to Planner, which receives the validated observation in its own invocation context. Each parallel child starts with the information available when its batch was admitted.
- A Multi-Agent validation reply carries verifier-backed allocated and unmet minutes, an ordered prefix of per-task priority minutes, allocation count and warning codes. Supervisor can choose any verified reference. Rescue retains priority comparison and Planner grant-order tie-breaking.
- Native transport and tool admission preserve normalized terminal causes. The worker retains a cause recorded before cutoff if computation returns late. Recoverable slot, executor, proposal and delegation denials remain visible in the allowlisted trace. A child HTTP provider failure retains the `DELEGATION_FAILED` receipt and records `PROVIDER_FAILED` as its detailed trace cause.
- The Multi-Agent prompt and pilot identifiers advance to `w6.4-multi-agent-v2` and `w6.4-pilot-v2`. These identify the changed native contracts for newly accepted runs. Runtime policy validation checks the frozen identity before calling the provider. Pilot decisions W6.4-02 through W6.4-04 retain their existing status.

## W6.3

[Thiết kế đã duyệt](../../dev-plan/W6.3-single-agent/detail-design.md). Các thay đổi runtime đã đối chiếu qua source:

- `PlanningBudgetPlanner`, `PlanningExecutionContext` cấp lượt theo deadline từ policy và đóng quyền reasoning với pool dưới cơ chế đồng bộ. Giữ riêng giới hạn từng strategy, gồm grant dự phòng một lần trong execution deadline. Nhánh tranh ngân sách MULTI_AGENT chỉ xuất hiện trong test hợp đồng.
- `SingleAgentPlanningStrategy`, `PlanningNativeTransport`, `SingleAgentTools` và `SingleAgentLoop` dùng Spring AI native một request mỗi bước. Tool đọc snapshot alias hóa, kiểm tra JSON nghiêm ngặt, bảo toàn candidate bất biến và chỉ cho submit mã thuộc claim. Các phép tính tool đọc dùng `PlanningAgentFacts` với `PlanningEngine` và `PlanningFallback` hiện hành. Transport kiểm tra giới hạn byte và cấu trúc trước khi phản hồi vào history.
- `PlanningProvider` lưu `agentPolicy` với prompt version/hash và limits; worker kiểm lại policy trước compute, `PlanningRunService` nhận SINGLE_AGENT và vẫn chặn run MULTI_AGENT mới. `PlanningWorker` phân biệt SUCCESS, PARTIAL, FALLBACK, FAILED, giữ candidate đã submit hợp lệ trước compute cutoff ngay cả khi Future hoàn tất muộn, dùng cùng transaction xuất bản, live verifier và CAS của W6.2. `PlanningWorkerTransactions`, `PlanningSummary`, `PlanningRunTerminal` và `TraceRecorder` giữ nguồn, outcome, usage, phiên bản prompt theo claim và trace đã lọc; các trường JSON bổ sung tương thích với dữ liệu cũ. Backend không thêm migration.
- `PlannerView.vue` ghi tuần đã chọn và ID của run đang chờ vào `sessionStorage`, theo tab, tài khoản, phiên xác thực và tuần của run. Khi reload, `planningApi.run(id, signal)` lấy trạng thái qua GET owner-scoped hiện có. View kiểm ID và tuần, mở lại SSE nếu run còn chạy hoặc tải draft nếu đã terminal. Epoch và AbortSignal loại kết quả của tuần hoặc phiên cũ. Bản ghi được dọn sau terminal, 404 hay sai ID/tuần và giữ khi lỗi kết nối để retry. Khôi phục này bắt đầu sau khi FE biết ID từ POST thành công; reload trước receipt cần quy trình phát hiện run khác. Không lưu bearer token hoặc nội dung kế hoạch trong phần tracking. Hợp đồng API, trạng thái SSE và Apply tường minh theo kế hoạch giữ nguyên.

## W6.2

- `PlanningRunService`, `PlanningRunPolicy`, `PlanningRunRepository` và `V9__planning_run_policy.sql` lưu policy khi nhận Generate, giữ replay theo owner và ghi terminal metadata cùng revision receipt.
- `PlanningWorker`, `PlanningExecutionContext` và `PlanningWorkerTransactions` điều phối hai baseline theo deadline tuyệt đối, giữ candidate đã xác minh và kiểm tra quyền ghi draft lần cuối sau flush. `PlanningEngine` tái dùng vector ưu tiên BR-PLAN-006 để chọn candidate đã xác minh.
- `PlanningProvider`, `PlanningModelTracer`, `WorkflowPlanningStrategy` và `DeterministicPlanningStrategy` thực thi hai baseline. Endpoint dùng để định danh route và gọi SDK được chuẩn hóa cùng nhau. Route lưu ở dạng digest và API key đến từ cấu hình riêng.
- `PlanningSummary`, `TraceRecorder`, `planningApi.ts` và `PlannerView.vue` chuyển outcome tới view và lưu mã, phiên bản và số liệu usage trong trace. [Báo cáo W6.2](test-plan-report.md#w62) ghi các kiểm thử liên quan.

## W6 v1 — Kết quả lịch sử

[Index](../W6-generation.md). Implemented and verified: durable lease and snapshot capture, computation outside transactions, claim/input/base freshness checks before publication. Profile, Planning and Review plus exact deterministic validation must complete before attributing AI; unavailable/invalid output uses validated rule fallback. Apply/discard and fingerprint-bound multiweek archive use owner locks, version checks and durable receipts. See the [final report](test-plan-report.md#final-verification---2026-12-17).

Summary uses the captured snapshot and exact candidate. Capacity is an explicit UPPER_BOUND after busy/sleep union, cutoff, daily cap and protected history; breaks, deadlines and minimum session length may lower usable minutes. Demand excludes other-week reservations. Shortfalls do not assert an unproven cause.

FE reads fallback from `summary.provenance`; revision `source=GENERATE` records command origin. Future impacted sessions can enter integrated archive preparation; the server authoritatively blocks ongoing sessions and revalidates at confirmation. Only a fully loaded, version-consistent complete review set can submit. Mobile confirmation has a bounded height and scrollable body. Date fields preserve required/range validation, accessible labels and existing time semantics.

Changed areas: BE planning controllers/domain/repositories/services/provider/summary engine, V8 migration, course command integration, error handling and environment configuration; FE planning/course/calendar services, stores, views, shared date/dialog controls and dev proxy; corresponding BE/FE tests and local browser harnesses. Planning documents retain design intent while this note records implementation outcomes. The exact local file inventory is `.tmp/w6-final-changed-files.txt`.
