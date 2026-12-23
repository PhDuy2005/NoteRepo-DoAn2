# W7 · AC

[Chỉ mục](../W7-manual-edit.md)

Theo [yêu cầu](requirements.md) và [thiết kế đề xuất](detail-design.md), nghiệm thu từng dòng bằng [ca tương ứng](test-plan-report.md). Áp dụng [W7-01 amendment, W7-02 và W7-03](minor-adr.md) được duyệt ngày 2026-12-23.

- **AC1 · Chỉnh cả hai loại lịch** — Lịch đúng loại, lịch sử bất biến và remaining không đổi sau cả sáu thao tác. Dời phiên Active đã kết thúc chưa check-in sang tương lai trả ID thay thế, bỏ allocation cũ khỏi bản mới và giữ lịch sử. Dời phiên chưa bắt đầu cùng task giữ ID.
- **AC2 · Ranh giới validator** — Cảnh báo khi nghỉ dưới 15 phút, chấp nhận các biên hợp lệ và từ chối mọi vi phạm cứng kể cả có xác nhận.
- **AC3 · Xác nhận và audit** — Mỗi override có một audit hợp lệ, ràng buộc đúng nội dung và xung đột.
- **AC4 · Toàn vẹn khi tranh chấp** — Cả ba lệnh đòi If-Match và key hợp lệ. Cùng key và lệnh replay receipt gốc. Đổi lệnh trong cùng operation trả IDEMPOTENCY_CONFLICT. Hai request đồng thời không nhân revision hoặc audit. Lỗi ghi không để lại receipt hay thay đổi.
- **AC5 · UI và bảo vệ ghim** — Lịch phản ánh trạng thái server và AI giữ nguyên phiên ghim.
- **AC-X** — Cách ly owner, không mất dữ liệu khi migration, không ghi dở dang khi cạnh tranh và không có truy vấn trong service. Chờ kiểm tra tích hợp thật W7/W8.
