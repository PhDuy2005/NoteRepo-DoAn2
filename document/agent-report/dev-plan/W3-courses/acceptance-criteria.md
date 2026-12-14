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
| AC09 | Với task thật, mọi liên kết đều dẫn tới xác nhận. Bảo toàn lịch sử và xử lý đúng các phiên bị ảnh hưởng theo quyết định D-09 sau khi chốt. | R2, R5 | T08 |

AC01–08 đánh giá phạm vi W3. AC09 chờ W4 và các mốc lịch tương ứng. Kết quả trên môn không có liên kết chưa đủ để kết luận toàn bộ UC-03 đạt.
