# W2 — Minor ADR

[Chỉ mục](../W2-availability.md) · [Thiết kế](detail-design.md) · [Decision register](../../../approved-application-docs/system-design/08-decision-register.md)

**Nguồn quyết định ngày 2026-12-14** — Chủ dự án xác nhận trong hội thoại về dev-plan W2, “01: giờ ngủ mặc định là 23-7, user có thể điều chỉnh nhưng không trễ hơn 24g và ngủ tối thiểu 6 tiếng” và “02-04: oke”. Áp dụng trong W2. Các quyết định toàn dự án ngoài phạm vi này giữ nguyên.

## W2-01 · D-02 · ĐÃ CHỐT — Giờ nghỉ nào bị trừ?

[FR-SCHEDULE-002](../../../approved-application-docs/functional-requirement/schedule-availability.md#fr-schedule-002) yêu cầu trừ giờ nghỉ mặc định nhưng chưa cho mốc giờ. Chủ dự án chọn mặc định 23:00–07:00 và cho phép chỉnh giờ đi ngủ, giờ thức dậy. Giờ đi ngủ muộn nhất là 24:00, thời lượng ngủ ít nhất 360 phút. Phương án cố định không đáp ứng nhu cầu cá nhân. Với mặc định, tuần không có lịch bận còn 112 giờ rảnh. Cần mở rộng hồ sơ, API, UI và tính lại khoảng rảnh khi thay đổi. Đề xuất kỹ thuật dùng một khoảng ngủ đêm hằng ngày, tuần thứ Hai đến Chủ nhật theo Asia/Ho_Chi_Minh.

## W2-02 · UC-02 5a, D-05 · ĐÃ CHỐT — Xác nhận ghi đè có xóa dữ liệu cũ?

[UC-02](../../../approved-application-docs/use-case/use-cases.md) dùng từ “ghi đè”. [Mô hình miền](../../../approved-application-docs/system-design/02-domain-model.md) đề xuất hợp các khoảng trùng. Đã chọn giữ cả hai bản ghi, chỉ trừ phần giao một lần và lưu bằng chứng xác nhận. Ví dụ thêm 10–12 giờ vào lịch 9–11 giờ thì vẫn bận từ 9 đến 12 giờ. Nếu thay thế hoặc cắt lịch cũ, phải quyết định phần 9–10 giờ, tác động đến các tuần khác và cách phục hồi trước khi viết thao tác lưu. Quyền ghi đè phiên học, lịch sử và pin của D-05 vẫn mở riêng.

## W2-03 · D-10 · ĐÃ CHỐT — Trả cảnh báo và bảo vệ lệnh ghi thế nào?

Theo [API đề xuất](../../../approved-application-docs/system-design/04-api-contract.md), đã chọn thêm details tùy chọn cho 409, gửi lại fingerprint và cờ xác nhận. Phương án giữ nguyên cấu trúc lỗi cần API xem trước và vòng đời token riêng. Dùng If-Match bắt buộc khi sửa/xóa, tùy chọn khi tạo và FE luôn gửi. Idempotency-Key bắt buộc khi tạo/xóa, hỗ trợ khi sửa. Cần kiểm thử tương thích client W1 và hai tab.

## W2-04 · D-10/D-13 · ĐÃ CHỐT TÁI SỬ DỤNG · D-13 CÒN MỞ — Tái sử dụng receipt và giữ dữ liệu bao lâu?

[Baseline V3](evidence.md) đã có bảng dùng chung. Đã chọn mở rộng cách ghi trạng thái và đọc kết quả theo operation, giữ tương thích receipt W1. Tách bảng sẽ lặp ràng buộc và cần thêm quy trình dọn dữ liệu. [Thiết kế DB](../../../approved-application-docs/system-design/03-database-design.md) nêu 7 ngày cho receipt như một phương án. Owner cần chọn thời hạn hoặc cửa sổ khác, hành vi retry sau hạn và chính sách lưu/xóa audit riêng trước triển khai công khai. Không tự bật xóa định kỳ hoặc mặc định lưu vô hạn.
