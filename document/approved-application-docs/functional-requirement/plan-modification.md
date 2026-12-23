# Study Plan Interaction & Modification

<a id="fr-modify-001"></a>
## FR-MODIFY-001 — Chỉnh sửa trực tiếp phiên học trên lịch

- **Mô tả:** Hệ thống phải cho phép sinh viên kéo thả hoặc mở hộp thoại chỉnh sửa để thay đổi ngày, giờ bắt đầu, giờ kết thúc của bất kỳ Study Session nào trong kế hoạch.
- **Tiêu chí chấp nhận:**
  - Cập nhật thời gian session ngay lập tức trên giao diện người dùng.
  - Hiển thị cảnh báo nếu vị trí mới trùng với lịch bận cố định.
- **Mức độ ưu tiên:** MUST.

**Nguồn và trạng thái:** `docs/requirements_analysis_v0.1.md`, mục 9.5, FR-MODIFY-001; được duyệt.

**Bổ sung W7-01/W7-03 · owner duyệt 2026-12-23.** Trong lịch Active của tuần hiện tại, dời phiên đã kết thúc và chưa check-in sang tương lai tạo logical session mới và giữ allocation gốc trong lịch sử. Phiên thay thế phải qua validator và được check-in theo điều kiện thông thường. Phiên chưa bắt đầu giữ logical ID khi dời cùng task. Phiên đang diễn ra và đã check-in được bảo vệ. Phiên ghim cần được bỏ ghim riêng trước khi dời. Nghỉ dưới 15 phút tạo cảnh báo. Trùng giờ bận đòi xác nhận tường minh với fingerprint và có audit. Các ràng buộc cứng khác vẫn bắt buộc. Xem [quyết định W7](../system-design/08-decision-register.md#w7-owner-decisions-and-w7-01-amendment--2026-12-23).

<a id="fr-modify-002"></a>
## FR-MODIFY-002 — Xóa hoặc thêm mới phiên học thủ công

- **Mô tả:** Hệ thống phải cho phép sinh viên tự do xóa một phiên học do hệ thống gợi ý hoặc tạo thêm một phiên học thủ công cho một task bất kỳ.
- **Tiêu chí chấp nhận:**
  - Thêm hoặc xóa session chỉ cập nhật kế hoạch học; không làm thay đổi Remaining Effort của task.
  - Remaining Effort chỉ giảm theo thời lượng thực tế đã học được ghi nhận qua các trạng thái hoàn thành hoặc hoàn thành một phần; session bị bỏ lỡ không làm giảm Remaining Effort.
- **Mức độ ưu tiên:** MUST.

**Nguồn và trạng thái:** `docs/requirements_analysis_v0.1.md`, mục 9.5, FR-MODIFY-002; được duyệt.
