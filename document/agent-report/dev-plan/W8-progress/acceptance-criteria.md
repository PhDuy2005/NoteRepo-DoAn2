# W8 · AC

[Chỉ mục](../W8-progress.md)

Theo [yêu cầu](requirements.md) và [thiết kế đề xuất](detail-design.md), nghiệm thu từng dòng bằng [ca tương ứng](test-plan-report.md). Các kỳ vọng phụ thuộc ADR OPEN chờ owner quyết định.

- **AC1 · Hạch toán** — Actual, credited và remaining khớp công thức đã chốt cho cả ba outcome.
- **AC2 · Biên và quyền ghi** — Chỉ nhận báo cáo đúng thời điểm, trạng thái lịch và miền giá trị.
- **AC3 · Replay và rollback** — Mỗi logical ID có tối đa một ledger và một lần cập nhật task.
- **AC4 · Tỷ lệ D-09** — Tỷ lệ và phút partial khớp D-09 kể cả khi mẫu số bằng 0. Sau dời theo W7-01, phút kế hoạch gồm cả hai allocation, mẫu số giữ phiên gốc và đếm phiên thay thế khi nó kết thúc. Phiên gốc chưa check-in không tạo MISSED.
- **AC5 · Lịch sử** — Revision mới và archive không thay đổi thống kê đã chốt.
- **AC6 · UI và dữ liệu thật** — Lịch, task và tổng kết đồng nhất sau tải lại hoặc mất phản hồi.
- **AC-X** — Cách ly owner, không mất dữ liệu khi migration, không ghi dở dang khi cạnh tranh và không có truy vấn trong service. Chờ kiểm tra tích hợp thật W7/W8.
