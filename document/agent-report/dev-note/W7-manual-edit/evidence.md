# W7 · Evidence

[Chỉ mục](../W7-manual-edit.md) · [Kết quả theo ca](test-plan-report.md#test-report)

- Flyway nâng user V2 qua V10 có dữ liệu lịch và audit V4 lên latest trên MySQL 8.4.13 tách biệt. Test kiểm record cũ, chấp nhận audit phiên chính chủ và từ chối audit trùng hoặc sai chủ.
- QA độc lập tái hiện T3 lỗi Apply tại plan 8/revision 47. Sau sửa so sánh khoảng bận bằng DTO có kiểu, retest Apply thành công tại revision 74. Audit của revision 74 trỏ allocation 378 và có đúng một hàng sau replay.
- QA độc lập thao tác ghim bằng bàn phím trên lịch thật, kiểm revision cũ trong lịch sử, đọc lại dữ liệu từ API sau reload và chụp form ở chiều rộng 1366 px và 375 px. Test Draft riêng kiểm focus, ghim, Apply và giữ dữ liệu nhập sau cạnh tranh hai lệnh.
- Truy vấn runtime nằm trên repository interface. Việc điều phối và xuất bản revision nằm trong service. Ràng buộc owner dùng ở cả truy vấn và các khóa ngoại của audit.

## F02 · Tích hợp main 2026-12-23

Fetch origin/main tại `9fd9cd24667be07e47aaec15301f428cf4af2ce9` và feature tại `a99d7aa901a48e1f1448459069909fded3bea509`. Merge không conflict tại `5df00fd1ea7dd182784e480f10cc6c1c5b2de8f8`; `git diff --name-status a99d7aa 5df00fd` rỗng: merge cập nhật topology, nội dung đã chứa W6 trước đó. V11–V14 hiện diện; kiểm thử nâng cấp và regression trên cây tích hợp được báo riêng trong test report, không suy ra PASS từ việc merge. Không sửa migration đã phát hành.

## Final Remediation · owner duyệt 2026-12-23

- [ManualSessionService](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ManualSessionService.java) chọn ID mới trước validation cho phiên lịch sử dời sang tương lai. Cơ chế publish và validator sẵn có áp dụng cho candidate thay thế. Đọc và ghi dữ liệu tiếp tục qua repository và service transaction.
- [ManualIdempotencyIntegrationTest](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/ManualIdempotencyIntegrationTest.java) kiểm required key, replay, xung đột payload/precondition/method, cạnh tranh và rollback receipt sau flush. [Báo cáo chạy](test-plan-report.md#final-remediation--owner-duyệt-2026-12-23).
- [ManualSessionValidation](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ManualSessionValidation.java) kiểm vi phạm cứng trước xác nhận busy. [ManualRevisionPublisher](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ManualRevisionPublisher.java) ghi audit theo allocation trong transaction của lệnh. W7-03 giữ cơ chế này.
