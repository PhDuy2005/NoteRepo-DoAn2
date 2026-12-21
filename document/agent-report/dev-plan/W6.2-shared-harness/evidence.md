# Evidence

[Chỉ mục W6.2](../W6.2-shared-harness.md) · [Báo cáo closure hiện hành](../../dev-note/W6-generation/test-plan-report.md#w62-final-closure-test-report). Khảo sát tĩnh tại `4f39d7e`.

| Bằng chứng | Hệ quả cho W6.2 |
|---|---|
| [Roadmap W6.1](../../../approved-application-docs/system-design/06-implementation-roadmap.md) và [plan W6](../W6-generation.md) đặt baseline ở W6.3. | Phân kỳ cũ lệch với yêu cầu trực tiếp ngày 2026-12-20. Dùng yêu cầu mới cho scope W6.2, ghi rõ trong index W6 và giữ tài liệu được duyệt làm nguồn yêu cầu. |
| [Kiến trúc §4](../../../approved-application-docs/system-design/05-agent-architecture.md#4-deterministic-constraint-validator) gọi ngưỡng so với W5 fallback là proposal, còn §5 nhắc so vector với baseline và verifier thực thi ngưỡng. | Có xung đột wording/rule. Yêu cầu W6.2 chỉ định giữ verifier, nên giữ nguyên BR-PLAN-006 đang chạy. Đây là blocker nếu đổi rule, không cản việc trích harness. [PlanningEngine](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/engine/PlanningEngine.java) |
| [RunService](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningRunService.java) đã ghi deadline 60s. [Worker](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningWorker.java) tính compute từ lúc bắt đầu chạy với budget mặc định 12s. | Dùng acceptedAt làm mốc cho cả hai hạn và cập nhật lease/timeout đồng bộ. |
| [Provider](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/PlanningProvider.java) gọi PROFILE → PLANNING → REVIEW và tự fallback. Input đã có requiredOrder do Java tính và validation trước REVIEW. | Tận dụng phần có sẵn cho WORKFLOW. Đưa lựa chọn fallback và kết quả terminal về worker/harness. |
| [Worker transactions](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningWorkerTransactions.java) đã có owner lock, live revalidation và finish CAS trước phần ghi draft. [V8](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V8__planning_run.sql) chưa lưu policy/outcome. | Chuyển guard deadline tới cả cuối publication và ghi receipt/metadata cùng transaction. Thêm migration, giữ nguyên vòng đời. |
| [FE parser](../../../../FE/src/services/planningApi.ts) và [PlannerView](../../../../FE/src/views/PlannerView.vue) coi draft RULE_BASED là fallback. | Thêm outcome vào summary và chỉnh nhãn cho DETERMINISTIC/PARTIAL. |
| [TraceRecorder](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/trace/TraceRecorder.java) hiện chỉ cho phép model_call/verifier. | Thêm loại event và metadata allowlist cần thiết, giữ tracing tùy chọn. |

[W6 report lịch sử](../../dev-note/W6-generation/test-plan-report.md#verification-for-w6-temp) ghi kết quả của pipeline trước đây. [Báo cáo W6.2](../../dev-note/W6-generation/test-plan-report.md#w62) ghi bằng chứng của lần triển khai này.
