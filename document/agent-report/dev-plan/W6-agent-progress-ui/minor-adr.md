# Theo dõi agent tạo lịch · Minor ADR

[Chỉ mục](../W6-agent-progress-ui.md)

Nguồn quyết định cho cả ba mục ngày 2026-12-22 là phản hồi của owner trong cuộc trao đổi về Agent Progress UI. Owner chọn phương án hộp thoại nổi cho UI-01 và đồng ý đề xuất UI-02, UI-03. [W6-07](../W6-generation/implementation-contract.md) đã chốt SSE.

| ID | Câu hỏi | Quyết định và hệ quả | Lựa chọn khác | Trạng thái |
|---|---|---|---|---|
| UI-01 | Đặt tiến trình ở đâu? | Hộp thoại nổi che lịch. Người dùng có thể đóng và mở lại để theo dõi cùng lượt. | Bảng thu gọn dưới cấu hình. | APPROVED |
| UI-02 | Chi tiết đến mức nào? | Bốn mốc nghiệp vụ, vai trò bên trong bước xây dựng khi có bằng chứng. Cần hook backend và kiểm tra hiển thị song song. | Chỉ QUEUED/RUNNING/terminal làm được ngay với FE, chưa trả lời đủ câu hỏi đang ở bước nào. | APPROVED |
| UI-03 | Phục hồi bước sau reload thế nào? | Snapshot mới nhất trên run qua SSE và GET, thêm migration và số ghi giới hạn theo chuyển trạng thái. | Sự kiện chỉ trong bộ nhớ giảm ghi nhưng mất thông tin khi reconnect hoặc đổi instance. | APPROVED |
