# W7 · Evidence

[Chỉ mục](../W7-manual-edit.md)

Bằng chứng triển khai và lượt kiểm chứng thực tế nằm trong [Test Report W7](../../dev-note/W7-manual-edit/test-plan-report.md#test-report).

## Baseline tại 5b6781d · 2026-12-22

[Migration V7](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V7__planning_foundation.sql) tách study_session và plan_session. [Thư mục migration](../../../../BE/EduMate/EduMate/src/main/resources/db/migration) hiện tới V10. Đối chiếu [schema dự kiến](../../../approved-application-docs/system-design/03-database-design.md) trước khi thêm ràng buộc.

V7 có MANUAL_DRAFT, MANUAL_ACTIVE, pinned và override_origin_allocation_id. Cần kiểm tra nguồn xác nhận khi sao chép. [PlanningCommandService](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningCommandService.java) đã có Apply và discard. [PlanningEngine](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/engine/PlanningEngine.java) là điểm đối chiếu validator, không dùng tiêu chí ưu tiên AI để phủ quyết lựa chọn thủ công.

[WeeklyCalendarView](../../../../FE/src/views/WeeklyCalendarView.vue) đọc active revision nhưng truyền read-only ngoài mock và chặn các handler ghi. [Dialog hiện có](../../../../FE/src/components/domain/SessionEditDialog.vue) là điểm bắt đầu cho UI. Đây là đối chiếu source. [Kết quả W6.5](../../dev-note/W6.5-initial-evaluation.md) chỉ phản ánh phạm vi đánh giá W6.5.

Lượt phê duyệt 2026-12-23 dùng HEAD 420399d làm baseline. [Kết quả Final Remediation](../../dev-note/W7-manual-edit/test-plan-report.md#final-remediation--owner-duyệt-2026-12-23).
