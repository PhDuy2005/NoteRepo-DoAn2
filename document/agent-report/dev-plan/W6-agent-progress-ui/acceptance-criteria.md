# Theo dõi agent tạo lịch · AC

[Chỉ mục](../W6-agent-progress-ui.md)

Đối chiếu [yêu cầu](requirements.md) và [ca kiểm thử](test-plan-report.md).

| AC | Điều kiện nghiệm thu | Ca |
|---|---|---|
| AC1 · R1 | Người dùng thấy tuần, bước hiện tại và bước tiếp theo, phân biệt đã xong, đang làm và đang chờ ngay khi có snapshot phù hợp. | T1 |
| AC2 · R1 | Tên vai trò, lượt sửa và dự phòng khớp công việc thật, kể cả làm song song hoặc bỏ qua bước. Không có phần trăm mô phỏng. | T2 |
| AC3 · R2 | Reconnect hoặc reload phục hồi đúng lượt, chống lùi trạng thái do sự kiện cũ, không tạo run mới. Client cũ và server cũ vẫn dùng được. | T3 |
| AC4 · R3 | Không lộ dữ liệu nội bộ hoặc chéo tài khoản. Callback muộn không ghi đè terminal. | T4 |
| AC5 · R3, R4 | Lỗi, stale, tải draft thất bại có hành động riêng. Chỉ Apply tường minh mới đổi lịch Active. | T5 |
| AC6 · R1 | Đóng hộp thoại vẫn theo dõi cùng lượt. Mở lại hiển thị bước mới nhất, không tạo lượt hoặc stream trùng. Khi kết thúc lúc đóng, có hành động tiếp theo mà không tự mở. Bàn phím, trình đọc màn hình và giao diện hẹp dùng được. | T6 |
| AC7 · R2, R3 | Lỗi lưu tiến trình không đổi kết quả tạo lịch. Không ghi theo token, không query trong service. | T7 |
