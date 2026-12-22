# Minor ADR

[Chỉ mục](../W6-agent-progress-ui.md) · [Quyết định owner](../../dev-plan/W6-agent-progress-ui/minor-adr.md)

PlannerView đọc lại con trỏ sau khi tải revision của lượt vừa thành công. Nếu con trỏ đã thay đổi trong lúc tải, view tải trạng thái hiện hành và hiển thị thao tác phục hồi. Lần đọc thêm giảm nguy cơ trình bày bản nháp khác như kết quả của lượt cũ. API Apply vẫn kiểm tra phiên bản khi người dùng xác nhận.

Worker lưu snapshot cuối trong receipt đã có của lượt tạo. Ghi cùng giao dịch kết thúc bảo đảm GET và SSE có thể phục hồi kết quả ngay cả khi cập nhật trung gian chưa được lưu. Các cập nhật sau khi kết thúc bị điều kiện trạng thái RUNNING chặn.
