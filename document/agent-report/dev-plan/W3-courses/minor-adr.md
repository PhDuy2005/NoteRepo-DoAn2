# W3 — Minor ADR

[Chỉ mục W3](../W3-courses.md) · [Yêu cầu](requirements.md)

Nguồn quyết định cho cả năm mục là phản hồi “approve” của chủ dự án ngày 2026-12-15 sau khi xem đề xuất W3. Phạm vi duyệt là triển khai W3. Các quy tắc về task và phiên học là đầu vào bàn giao cho các mốc sau, chưa chốt toàn bộ D-09.

| ID và trạng thái | Câu hỏi và lựa chọn | Quyết định và hệ quả |
|---|---|---|
| W3-01 · Đã duyệt 2026-12-15 | [D-09](../../../approved-application-docs/system-design/08-decision-register.md) nên lưu trữ hay xóa vật lý? Xác nhận mọi lần hay chỉ khi có task? | Lưu trữ sau xác nhận mọi lần. Giữ lịch sử, ẩn khỏi danh sách đang học. W4 hiển thị cả liên kết đã hoàn thành, chỉ lưu trữ task chưa xong. Khi có lịch, chặn phiên đang diễn ra, chỉ loại phiên tương lai chưa check-in bằng revision được sinh viên xác nhận. Xóa vật lý cần thiết kế lại FK và lịch sử. |
| W3-02 · Đã duyệt 2026-12-15 | [R1](requirements.md) cần phân kỳ ngay hay chỉ một danh mục đang học? | Một danh mục đang học theo owner. Chưa lọc được các kỳ độc lập. Nếu cần nhiều kỳ, chốt định danh kỳ, chuyển kỳ và phạm vi truy vấn trước V5. |
| W3-03 · Đã duyệt 2026-12-15 | [R2 và R4](requirements.md) cho quản lý môn trước khi có hồ sơ hay yêu cầu hoàn tất W1? | Yêu cầu hồ sơ và dẫn tới màn hồ sơ khi thiếu. Nếu cho dùng trước W1 cần thay khóa, phiên bản và FK. |
| W3-04 · Đã duyệt 2026-12-15 | [Roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md) cho phép gộp V5 hay tách migration W4? | V5 chỉ tạo course, W4 dùng số tiếp theo còn trống. Điều phối lại số của các mốc chưa phát hành theo [thiết kế DB](../../../approved-application-docs/system-design/03-database-design.md). Không sửa V5 đã áp dụng. |
| W3-05 · Đã duyệt 2026-12-15 | [UC-03 và FR](requirements.md) cho bỏ qua thao tác chọn màu hay bắt buộc chọn thủ công? | Giữ màu mặc định [#4765BC](evidence.md) và cho đổi. API yêu cầu màu hợp lệ để mọi môn có màu khi lưu. |

[D-13](../../../approved-application-docs/system-design/08-decision-register.md) còn mở trước khi dùng công khai. Lưu trữ môn không quyết định thời hạn giữ dữ liệu.
