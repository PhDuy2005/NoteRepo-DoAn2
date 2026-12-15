# W3 — Acceptance Criteria

[Chỉ mục W3](../W3-courses.md) · [Nguồn R1–R5](requirements.md) · [Thiết kế đề xuất](detail-design.md) · [Kế hoạch kiểm thử](test-plan-report.md)

Các tiêu chí kỹ thuật dưới đây áp dụng theo [phương án W3 đã duyệt](minor-adr.md). Chưa có kết quả nghiệm thu.

| ID | Điều kiện quan sát được | Nguồn | Kiểm tra |
|---|---|---|---|
| AC01 | Tạo môn chỉ với tên và màu mặc định. Sau tải lại không xuất hiện mã UIT tự gán. Sửa tên, màu, mã, giảng viên và xóa hai trường tùy chọn được. | R1–R3 | T01, T03, T07 |
| AC02 | Danh sách đúng chủ, đúng bộ lọc và tổng số. Tên trùng không làm lặp hoặc mất dòng giữa các trang khi dữ liệu ổn định. | R1, R4 | T02–03 |
| AC03 | Tên trắng, quá độ dài, màu sai, ownerId hoặc trọng số bị từ chối, dữ liệu và phiên bản giữ nguyên. | R1, R3–R4 | T01, T03 |
| AC04 | Không rò thông tin qua danh sách, chi tiết, sửa, xem trước, lưu trữ hoặc replay. Không thể gán owner qua request. | R4 | T04 |
| AC05 | Ghi thành công tăng phiên bản đúng một lần. Replay, lỗi, hủy và stale không tạo thay đổi phụ. Hai lệnh cùng phiên bản cạnh tranh chỉ một lệnh mới thành công. | R4 | T05–06 |
| AC06 | Xem trước môn chưa liên kết không ghi DB. Xác nhận hợp lệ ẩn môn khỏi danh sách đang học và giữ bản ghi. Dấu sai hoặc cũ không gây lưu trữ. | R2, R5, W3-01 | T06–07 |
| AC07 | V5 chạy trên DB mới và sau V4, giữ dữ liệu W1/W2. Truy vấn chỉ ở repository interface. Vi phạm quy tắc này giữ nghiệm thu ở trạng thái chờ. | R4–R5, [AGENTS.md](../../../../AGENTS.md) | T02 |
| AC08 | Giao diện tiếng Việt xử lý lỗi và chuyển tài khoản an toàn. Task và lịch mẫu vẫn hoạt động tách biệt. | R1–R4 | T07 |
| AC09 | Với Task/Session thật, mọi archive có impact preview/confirmation đúng. Tuân thủ D-09 đã duyệt: completed task giữ nguyên; unfinished task archive cùng course mà giữ effort/history; ongoing session block; future unchecked sessions kể cả pinned chỉ bị bỏ qua qua revision đã được student xác nhận áp dụng; lịch sử và progress snapshot bảo toàn. | R2, R5, [D-09](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md) | T08 + W4/W5/W6/W8/W9 gates |

### Gate bổ sung cho finding Archive Impact

Các tiêu chí dưới đây là kiểm tra kế hoạch, chưa có kết quả cho tới khi ghi trong dev-note.

| ID | Điều kiện quan sát được | Bằng chứng cần có |
|---|---|---|
| AI01 | Lifecycle module chưa triển khai, đã tích hợp nhưng không có dependency, và tích hợp lỗi/misconfiguration được phân biệt; chỉ trường hợp đầu và successful empty-read được xem là empty. Lỗi fail closed, không ghi course/version/receipt. | Unit/contract tests; MySQL rollback integration test |
| AI02 | Provider thật đọc theo cả ownerId và courseId trong transaction; owner khác không lộ impact. | W4 provider implementation và MySQL test với entity thật |
| AI03 | Mutation dependency cùng owner lock/version protocol và cạnh tranh preview-confirm không làm confirmation cũ lọt qua. | Tích hợp real provider + concurrent database test |
| AI04 | Archive thật giữ đúng history và xử lý entity liên kết theo D-09 đã được owner chốt. | End-to-end/database evidence theo milestone gates |

AI01–AI04 không thay thế AC09/T08. Test doubles không đủ để PASS AI02–AI04 hoặc kết luận UC-03 tích hợp. D-09 được approved; các implementation gate vẫn pending.

AC01–08 đánh giá phạm vi W3. AC09 chờ W4 và các mốc lịch tương ứng. Kết quả trên môn không có liên kết chưa đủ để kết luận toàn bộ UC-03 đạt.
