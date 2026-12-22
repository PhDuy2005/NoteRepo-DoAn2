# W7 · Minor ADR

[Chỉ mục](../W7-manual-edit.md) · [Quyết định đang mở](../../dev-plan/W7-manual-edit/minor-adr.md)

- **W7-01 · APPROVED 2026-12-23.** Owner phản hồi “approved” sau khi điều phối viên trình bày W7-01 và W8-01/02/03. Có thể sửa phiên đã kết thúc chưa ghi nhận trong Active tuần hiện tại. Giữ logical ID khi dời, giữ revision cũ làm bằng chứng D-09, và yêu cầu lưu bỏ ghim trước khi dời, đổi công việc hoặc xóa. Có thể sửa phiên vừa đủ điều kiện thành khoảng đã kết thúc hoặc tương lai trong cùng tuần. Phiên mới, hoặc phiên tương lai đổi giờ, phải có giờ bắt đầu tương lai. W8 so với allocation có hiệu lực lúc bắt đầu để chặn check-in sai snapshot.
- **W7-02 · OPEN.** Dùng If-Match là revision ID trên ba endpoint mới theo API contract. POST và lần gửi xác nhận cần key. PATCH và DELETE thường nhận key nếu client gửi. Giao diện luôn truyền key. Lựa chọn yêu cầu key cho PATCH và DELETE vẫn mở.
- **W7-03 · OPEN.** BR-PLAN-007 cho ngoại lệ nghỉ ngắn thủ công. W7 báo cảnh báo theo quy tắc này, giới hạn xác nhận ở trùng giờ bận và giữ các vi phạm cứng.
- **Khám phá lịch sử · quyết định kỹ thuật.** Thêm GET paged trên collection revisions của plan để người dùng tìm revision có quyền xem. Màn lịch sử dùng GET revision hiện có để mở snapshot.
