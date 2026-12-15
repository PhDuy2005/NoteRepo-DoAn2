# W3 — Minor ADR

[Chỉ mục W3](../W3-courses.md) · [Yêu cầu](requirements.md)

Nguồn quyết định cho W3-01 đến W3-05 là phản hồi “approve” của chủ dự án ngày 2026-12-15 sau khi xem đề xuất W3. D-09 được owner phê duyệt bổ sung ngày 2026-12-15; nội dung chuẩn và phase gates nằm trong [approved decision](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md). Approval của policy không đồng nghĩa implementation/acceptance.

| ID và trạng thái | Câu hỏi và lựa chọn | Quyết định và hệ quả |
|---|---|---|
| W3-01 · Đã duyệt 2026-12-15 | [D-09](../../../approved-application-docs/system-design/08-decision-register.md) nên lưu trữ hay xóa vật lý? Xác nhận mọi lần hay chỉ khi có task? | Lưu trữ mềm sau xác nhận mọi lần. Giữ lịch sử, ẩn khỏi danh sách đang học. W4 preview cả task hoàn thành/chưa hoàn thành; task hoàn thành giữ nguyên, task chưa xong lưu trữ cùng course nhưng giữ remaining/history. Session ongoing block; future unchecked kể cả pinned chỉ remove qua revision đã được sinh viên xác nhận và apply; giữ revision cũ. Quy tắc chi tiết đã approved tại D-09 và chờ các milestone implementation/evidence. |
| W3-02 · Đã duyệt 2026-12-15 | [R1](requirements.md) cần phân kỳ ngay hay chỉ một danh mục đang học? | Một danh mục đang học theo owner. Chưa lọc được các kỳ độc lập. Nếu cần nhiều kỳ, chốt định danh kỳ, chuyển kỳ và phạm vi truy vấn trước V5. |
| W3-03 · Đã duyệt 2026-12-15 | [R2 và R4](requirements.md) cho quản lý môn trước khi có hồ sơ hay yêu cầu hoàn tất W1? | Yêu cầu hồ sơ và dẫn tới màn hồ sơ khi thiếu. Nếu cho dùng trước W1 cần thay khóa, phiên bản và FK. |
| W3-04 · Đã duyệt 2026-12-15 | [Roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md) cho phép gộp V5 hay tách migration W4? | V5 chỉ tạo course, W4 dùng số tiếp theo còn trống. Điều phối lại số của các mốc chưa phát hành theo [thiết kế DB](../../../approved-application-docs/system-design/03-database-design.md). Không sửa V5 đã áp dụng. |
| W3-05 · Đã duyệt 2026-12-15 | [UC-03 và FR](requirements.md) cho bỏ qua thao tác chọn màu hay bắt buộc chọn thủ công? | Giữ màu mặc định [#4765BC](evidence.md) và cho đổi. API yêu cầu màu hợp lệ để mọi môn có màu khi lưu. |

[D-13](../../../approved-application-docs/system-design/08-decision-register.md) còn mở trước khi dùng công khai. Lưu trữ môn không quyết định thời hạn giữ dữ liệu.

## Ghi nhận thiết kế bổ sung cho finding (không phải owner decision)

Đề xuất kỹ thuật tại [Detail Design](detail-design.md#hợp-đồng-tích-hợp-archive-impact-và-cổng-w4): provider theo module, lifecycle cấu hình `NOT_IMPLEMENTED`/`INTEGRATED`, fail-closed khi module được khai báo integrated nhưng provider không dùng được, đọc theo `(ownerId, courseId)` trong transaction. Đây là hợp đồng triển khai finding, không chốt cascade hoặc lịch sử.

| ID | Câu hỏi chưa được owner quyết định | Tình trạng / hệ quả |
|---|---|---|
| D-09 implementation | Khi nào policy archive và completion-rate được thực thi đầy đủ qua các module? | **APPROVED, IMPLEMENTATION PENDING**. Áp dụng nguyên văn [decision detail](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md); W4/W5/W6/W8/W9 gates bắt buộc. |
| W4+ acceptance | Provider thật và acceptance evidence cho Task/Session khi module có mặt. | **GATE bắt buộc**, không phải phạm vi W3. Test doubles không thể complete AC09/T08. |
