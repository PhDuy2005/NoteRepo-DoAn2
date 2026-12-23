# W7 · Detail Design

[Chỉ mục](../W7-manual-edit.md)

- `ManualSessionController` nhận POST, PATCH và DELETE trên lộ trình revision. `ManualSessionService` khóa profile rồi tuần, nạp lại trạng thái và kiểm precondition. `ManualRevisionPublisher` lưu revision, allocation, warning, audit và cờ hiện hành qua repository trong transaction của lệnh. Bản nháp giữ input version. Sửa lịch đang sử dụng tăng version và làm draft cũ stale.
- `V12__manual_session_override.sql` mở rộng bảng audit của V4, giữ đích block cũ và thêm đích allocation có khóa ngoại theo owner. Bản sao giữ tham chiếu nguồn. Apply đọc audit, giải mã thành danh sách khoảng bận có kiểu và so với xung đột hiện hành dưới khóa.
- Planning snapshot chỉ chuyển quyền giữ nguyên override sang AI khi khớp với allocation được bảo vệ và audit đang hợp lệ. Validator vẫn kiểm thời lượng, hạn nộp, cap, chồng phiên và task của phiên tương lai. Giờ ngủ nằm ngoài phạm vi ngoại lệ.
- `ManualSessionEditor` dùng form sửa phiên ở lịch tuần và trang lập kế hoạch. Xác nhận khoảng bận và xóa trong form. Hai màn hình tải lại phiên bản hiện hành sau khi lưu. Người dùng có thể mở lịch sử, chọn revision và xem các phiên từ snapshot gốc.
- W7-01 cho phép bỏ đúng allocation đã kết thúc và đủ điều kiện khỏi tập bảo vệ của thao tác Active hiện tại. Khoảng giờ đã chỉnh vẫn phải qua các kiểm tra cứng. Các bản sao đã lưu trước đó vẫn là nguồn cho truy vấn D-09 của W8.

## Điều chỉnh theo amendment W7-01 và W7-02

Service phân biệt phiên thay thế trước validation và publish, dùng cơ chế cấp logical ID của Add/Retask. Snapshot Active mới bỏ allocation cũ. Receipt bắt buộc cho mọi thao tác thủ công và được ghi trong cùng transaction với revision, version và audit. Route giữ envelope và precondition hiện có.
