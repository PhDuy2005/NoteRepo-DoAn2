# Minor ADR

[Chỉ mục](../W11-e2e-evaluation.md) · [Quyết định nguồn](../../dev-plan/W11-e2e-evaluation/minor-adr.md)

- **R01 · APPROVED**, owner ngày 27/12/2026. Trong 30 click bắt buộc, chọn 12 product E0/E1/E2/E4 cho PERF-01 thay cho mẫu gộp. 3 E3 product và 15 matched vẫn được kiểm và báo riêng. Không thay đổi giới hạn deadline.
- **W11-02 · Thiếu bằng chứng thực thi**. [PlanningBudgetLimits](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningBudgetLimits.java) chia trần calls theo strategy. [PlanningTokenUsage](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningTokenUsage.java) cộng usage sau phản hồi. Dry-run không chứng minh reserve nguyên tử tổng token chung trước dispatch. Giữ matched NOT VERIFIED. Model, cap, chi phí còn mở theo ADR nguồn.
- **W11-E11 · OPEN**. [PlanningRunService](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningRunService.java) kiểm mode, tuần, Active và queue trước khi lưu. Cần review chênh lệch giữa 422 đã định và admission quan sát được. Đề nghị giữ test đỏ để sửa riêng sau review. Nếu muốn đổi kỳ vọng phải đối chiếu lại nguồn yêu cầu và xin quyết định owner. Phase 1 không sửa hành vi.
