# W8 · Evidence

[Chỉ mục](../W8-progress.md)

[Bằng chứng triển khai](../../dev-note/W8-progress/evidence.md)

## Baseline tại 5b6781d · 2026-12-22

[Migration V7](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V7__planning_foundation.sql) tách study_session và plan_session. [Thư mục migration](../../../../BE/EduMate/EduMate/src/main/resources/db/migration) hiện tới V10. Đối chiếu [schema dự kiến](../../../approved-application-docs/system-design/03-database-design.md) trước khi thêm ràng buộc.

[AcademicTask](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/task/domain/AcademicTask.java) có remainingMinutes, complete và chặn đổi estimate sau credit. Cần nối ledger với trạng thái task. [planStore](../../../../FE/src/stores/planStore.ts) có deriveTaskProgress cho demo, không dùng nó để trừ lại sau POST. [PlanningCommandService](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningCommandService.java) là điểm kiểm tra stale khi Apply.

[WeeklyCalendarView](../../../../FE/src/views/WeeklyCalendarView.vue) đọc active revision nhưng truyền read-only ngoài mock và chặn các handler ghi. [Dialog hiện có](../../../../FE/src/components/domain/SessionCheckInDialog.vue) là điểm bắt đầu cho UI. Đây là đối chiếu source. [Kết quả W6.5](../../dev-note/W6.5-initial-evaluation.md) chỉ phản ánh phạm vi đánh giá W6.5.

Lượt phê duyệt 2026-12-23 dùng HEAD 420399d làm baseline. [Kết quả Final Remediation](../../dev-note/W8-progress/test-plan-report.md#final-remediation--owner-duyệt-2026-12-23).
