# Evidence

[Chỉ mục](../W6-agent-progress-ui.md) · [Baseline](../../dev-plan/W6-agent-progress-ui/evidence.md)

- [Đặc tả SSE](../../../../FE/src/services/planningApi.spec.ts) kiểm tra snapshot lỗi, thứ tự seq và kết nối lại.
- [Kiểm thử tích hợp PlannerView](../../../../FE/src/views/__tests__/PlannerFallback.spec.ts) kiểm tra khôi phục cùng run, callback cũ, con trỏ nháp thay đổi và điều kiện hiển thị “Xem bản nháp”.
- [Kiểm thử component](../../../../FE/src/components/domain/PlanningRunProgress.spec.ts) kiểm tra vai trò, luồng dự phòng, focus và khóa tương tác nền bằng Vue Teleport.
- [Kiểm thử worker trên MySQL](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/PlanningWorkerIntegrationTest.java) kiểm tra đọc lại snapshot, từ chối seq thấp và từ chối ghi sau terminal. [Kiểm thử lỗi ghi](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/planning/service/PlanningWorkerProgressTest.java) gây lỗi ở cập nhật tiến trình và xác minh worker vẫn đi đến bước publish.
- [Fixture Chrome](../../../../FE/scripts/w6-progress-browser.cjs) phục vụ SSE qua HTTP cục bộ. Ảnh open, closed, reconnecting, ready và failed cùng report.json nằm trong thư mục đầu ra FE/.tmp/w6-progress-browser-evidence. Báo cáo ghi kích thước hộp thoại 328 px ở viewport 360 px và 468 px ở viewport 1440 px, với tràn ngang bằng 0 ở cả hai.
