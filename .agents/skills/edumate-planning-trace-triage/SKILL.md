---
name: edumate-planning-trace-triage
description: Điều tra chỉ đọc một lượt Generate của EduMate khi thiếu JSONL, kế hoạch dùng rule-based fallback hoặc UI chưa giải thích rõ lý do xếp phiên. Dùng khi có runId, traceId, revisionId hoặc output AI Planner.
---

# Điều tra trace AI Planner của EduMate

Đọc quy ước repo và kiểm tra phiên bản W6 đang chạy. Giữ điều tra ở chế độ chỉ đọc. Dùng metadata đã được phép ghi theo [D-13](../../../document/approved-application-docs/system-design/decisions/D-13-data-privacy-lifecycle.md). Khi người dùng yêu cầu ghi payload thô, xử lý đó như một yêu cầu debug riêng với phạm vi được họ xác nhận. Khi trace local có payload, chỉ trích xuất các trường metadata cần cho kết luận.

## Tìm đúng trace

1. Ghép `Planning trace started runId=… traceId=…` với `Planning stream completed runId=… status=… revisionId=… errorCode=…` qua `runId`. Tra API theo `revisionId` của lượt đó để tránh đọc bản nháp do lượt khác sinh ra. Trong JSONL, `run_id` là UUID của trace.
2. Kiểm tra cấu hình hiệu lực của **process backend đã xử lý lượt chạy**. Đọc `application.yml` và đối chiếu `PLANNING_TRACE_ENABLED`, `PLANNING_TRACE_DIRECTORY`, `PLANNING_TRACE_RETENTION` với cách IDE, Gradle hoặc service khởi chạy. Đường dẫn mặc định `./local-data/operational-traces` tính từ working directory của backend. Repo root và `BE/EduMate/EduMate` là hai vị trí cần đối chiếu khi đã từng chạy từ cả hai nơi.
3. Nếu thiếu `${traceId}.jsonl`, tìm `Trace disabled: explicit positive retention is required` và `Operational trace persistence failed`. Dùng `traceId`, `seq`, `stage` và `failure` để xác định bước lỗi. `TraceContext` có thể được tạo trước sự kiện đầu tiên, vì vậy dòng bắt đầu chỉ xác nhận correlation. Khi đủ dữ liệu, kiểm tra khả năng lượt chạy kết thúc trước khi phát sự kiện hoặc file đã hết hạn. Ghi rõ nguyên nhân nào có bằng chứng.

## Đọc chuỗi sự kiện

Lọc theo UUID, sắp theo `seq` và đọc theo `attempt`. Với PowerShell, chạy đoạn sau sau khi gán `$tracePath` thành đường dẫn file đã xác nhận.

```powershell
Get-Content -LiteralPath $tracePath -Encoding UTF8 |
  ForEach-Object { $_ | ConvertFrom-Json -ErrorAction Stop } |
  Sort-Object seq |
  Select-Object seq, type, status, role, attempt, duration_ms, error, passed, decision, failures
```

- **Profile** cung cấp thứ tự ưu tiên task. **Planning** đề xuất các phiên. **Review** chấm phương án bằng rubric. **Verifier** là kiểm tra ràng buộc do Java thực thi và có thể từ chối ứng viên trước Review hoặc trước khi lưu bản nháp. Dùng chuỗi này để tìm lần thử bị chặn và lần thử cuối cùng.
- `model_call.status=success` xác nhận lượt gọi SDK trả về. Đọc sự kiện verifier và `summary.provenance` / `summary.fallbackReason` để biết ứng viên có được dùng hay fallback đã sinh lịch. `SUCCEEDED` của lượt chạy có thể đi cùng một bản nháp rule-based.
- Đi từ mã lỗi và vị trí trong chuỗi sự kiện đến code tương ứng. Nếu trace thiếu sự kiện hoặc mã lỗi, ghi rõ giới hạn bằng chứng, nhất là với fallback có lý do tổng quát.

## Giải thích phiên học trên UI

- Đối chiếu `sessions[].reasonFacts`, `source`, giờ bắt đầu/kết thúc và `zoneId` của revision với phiên hiển thị trong `FE/src/views/PlannerView.vue`. Dùng `logicalSessionId` để đối chiếu phiên khi cần. Kiểm tra lý do và hạn nộp được render hay UI chỉ hiện nội dung mặc định.
- Nêu điều dữ liệu chứng minh được. Ví dụ, `AVAILABLE_BEFORE_DEADLINE` cho biết phiên phù hợp với lịch rảnh và kết thúc trước hạn. Lý do chọn giờ này so với các giờ hợp lệ khác cần bằng chứng riêng. Đọc `preferredPeriodMatched` trước khi nói phiên khớp giờ ưu tiên.

Khi cần kiểm tra hành vi theo phiên bản, tìm `PlanningWorker`, `PlanningRunEvents`, `TraceRecorder`, `PlanningModelTracer`, `PlanningProvider`, `PlanningReview`, `PlanningWorkerTransactions` và `PlanningSummary` trong mã backend. Nếu nhánh có tài liệu tracing, dùng [W6 JSONL tracing](../../../document/agent-report/dev-note/W6-jsonl-tracing.md) để tìm schema và mẫu loopback.

Báo cáo gồm ID đã ghép, đường dẫn file thực tế hoặc phạm vi đã tìm, chuỗi attempt liên quan, kết quả revision và điều còn thiếu để giải thích lịch. Phân biệt điều xác nhận được và điều chưa đủ bằng chứng.
