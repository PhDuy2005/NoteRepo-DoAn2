# Detail Design

[Chỉ mục](../W6-agent-progress-ui.md) · [Thiết kế nguồn](../../dev-plan/W6-agent-progress-ui/detail-design.md)

- [PlannerView](../../../../FE/src/views/PlannerView.vue) giữ phiên theo dõi khi đóng hộp thoại. Việc tải bản nháp kiểm tra revision của lượt tạo với con trỏ bản nháp hiện hành trước khi bật “Xem bản nháp”.
- [PlanningRunProgress](../../../../FE/src/components/domain/PlanningRunProgress.vue) đưa hộp thoại ra dưới body, khóa vùng ứng dụng trong lúc mở và trả focus vào nút mở hoặc hành động còn khả dụng.
- [Planning API](../../../../FE/src/services/planningApi.ts) lọc phần mở rộng progress riêng với dữ liệu trạng thái, bỏ snapshot cũ và dùng lại SSE cho cùng lượt.
- [V11](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V11__planning_run_progress.sql) thêm snapshot tùy chọn. [PlanningRunRepository](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/repository/PlanningRunRepository.java) kiểm tra owner, quyền xử lý, thời hạn và seq trước khi ghi. Worker đưa cập nhật trung gian vào hàng đợi ghi riêng. Snapshot cuối đi cùng receipt của giao dịch kết thúc.
