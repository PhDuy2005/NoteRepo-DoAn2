# W7 · Evidence

[Chỉ mục](../W7-manual-edit.md) · [Kết quả theo ca](test-plan-report.md#test-report)

- Flyway nâng user V2 qua V10 có dữ liệu lịch và audit V4 lên latest trên MySQL 8.4.13 tách biệt. Test kiểm record cũ, chấp nhận audit phiên chính chủ và từ chối audit trùng hoặc sai chủ.
- QA độc lập tái hiện T3 lỗi Apply tại plan 8/revision 47. Sau sửa so sánh khoảng bận bằng DTO có kiểu, retest Apply thành công tại revision 74. Audit của revision 74 trỏ allocation 378 và có đúng một hàng sau replay.
- QA độc lập thao tác ghim bằng bàn phím trên lịch thật, kiểm revision cũ trong lịch sử, đọc lại dữ liệu từ API sau reload và chụp form ở chiều rộng 1366 px và 375 px. Test Draft riêng kiểm focus, ghim, Apply và giữ dữ liệu nhập sau cạnh tranh hai lệnh.
- Truy vấn runtime nằm trên repository interface. Việc điều phối và xuất bản revision nằm trong service. Ràng buộc owner dùng ở cả truy vấn và các khóa ngoại của audit.
