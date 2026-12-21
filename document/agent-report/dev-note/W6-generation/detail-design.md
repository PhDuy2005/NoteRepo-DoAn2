# Detail Design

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
