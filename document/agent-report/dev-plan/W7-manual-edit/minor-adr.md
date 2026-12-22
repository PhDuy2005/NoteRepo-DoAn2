# W7 · Minor ADR

[Chỉ mục](../W7-manual-edit.md)

Theo [decision register](../../../approved-application-docs/system-design/08-decision-register.md) và [phạm vi W5 đã duyệt](../W5-planning-foundation/minor-adr.md). Các đề xuất dưới đây lập ngày 2026-12-22. Khi chốt ghi nguồn và ngày quyết định.

## W7-01 · OPEN · D-05 cho phép sửa những phiên nào?

Đề xuất khóa phiên đang học hoặc đã check-in, chỉ sửa quá khứ chưa báo cáo trong tuần active hiện tại, giữ snapshot D-09 và không cho tạo check-in hồi tố sai allocation. Phương án khóa toàn bộ quá khứ đơn giản hơn nhưng thu hẹp UC-07. Cho sinh viên chủ động bỏ ghim trước khi dời hoặc xóa.

## W7-02 · OPEN · D-10 truyền xung đột và chống gửi lặp thế nào?

Đề xuất details trong envelope hiện hành và key bắt buộc cho POST/PATCH/DELETE. Phương án preview riêng và chỉ key POST cần thêm đường dẫn và cách khôi phục PATCH/DELETE mất phản hồi.

## W7-03 · OPEN · Ngoại lệ thủ công nào được chấp nhận?

Đề xuất cảnh báo nghỉ dưới 15 phút, cho phép theo BR-PLAN-007, chỉ xác nhận override giờ bận. Nới deadline hoặc cap cần thay đổi quy tắc và validator riêng.
