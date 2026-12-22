# W7 · AC

[Chỉ mục](../W7-manual-edit.md)

Theo [yêu cầu](requirements.md) và [thiết kế đề xuất](detail-design.md), nghiệm thu từng dòng bằng [ca tương ứng](test-plan-report.md). Các kỳ vọng phụ thuộc ADR OPEN chờ owner quyết định.

- **AC1 · Chỉnh cả hai loại lịch** — Lịch đúng loại, lịch sử bất biến và remaining không đổi sau cả sáu thao tác.
- **AC2 · Ranh giới validator** — Chấp nhận các biên hợp lệ và từ chối mọi vi phạm cứng kể cả có xác nhận.
- **AC3 · Xác nhận và audit** — Mỗi override có một audit hợp lệ, ràng buộc đúng nội dung và xung đột.
- **AC4 · Toàn vẹn khi tranh chấp** — Chỉ một revision thắng cho mỗi base, lỗi ghi không để lại thay đổi.
- **AC5 · UI và bảo vệ ghim** — Lịch phản ánh trạng thái server và AI giữ nguyên phiên ghim.
- **AC-X** — Cách ly owner, không mất dữ liệu khi migration, không ghi dở dang khi cạnh tranh và không có truy vấn trong service. Chờ kiểm tra tích hợp thật W7/W8.
