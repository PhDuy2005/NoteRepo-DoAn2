# Re-planning

<a id="fr-replan-001"></a>
## FR-REPLAN-001 — Tái lập kế hoạch động khi có biến động

- **Mô tả:** Hệ thống phải cho phép sinh viên tái lập kế hoạch Active của mình trong tuần hiện tại theo múi giờ địa phương, từ thời điểm hiện tại đến hết tuần. Hành động thủ công khả dụng dù chưa có tín hiệu gợi ý hoặc thay đổi lịch bận.
- **Tiêu chí chấp nhận:**
  - Giữ nguyên 100% các phiên học đã hoàn thành trong quá khứ.
  - Chỉ phân bổ lại các phiên học chưa thực hiện vào các khung giờ rảnh còn lại của tuần.
  - Giữ phiên đã bắt đầu, đã check-in hoặc được ghim cùng dữ liệu gốc. Chỉ tái sử dụng danh tính của phiên tương lai có thể chỉnh khi task và giờ bắt đầu/kết thúc khớp chính xác. Phiên bù công việc quá khứ có danh tính mới.
  - Cho xem và xác nhận áp dụng phương án hợp lệ chỉ đáp ứng một phần effort. Giữ Active nếu phương án không phân bổ được phút nào vào phiên tương lai có thể chỉnh và sẽ bỏ phiên tương lai hiện có. Kết quả không đổi giữ nguyên Active revision. Giữ quy tắc W6-06 về nháp rỗng và ngoại lệ archive có xác nhận.
- **Mức độ ưu tiên:** MUST.

**Nguồn và trạng thái:** `docs/requirements_analysis_v0.1.md`, mục 9.7, FR-REPLAN-001; được duyệt. Bổ sung theo [W9-01/03/04, owner duyệt 2026-12-24](../system-design/08-decision-register.md#w9-owner-decisions--2026-12-24).

<a id="fr-replan-002"></a>
## FR-REPLAN-002 — Tự động kích hoạt đề xuất Re-plan khi có sai lệch

- **Mô tả:** Hệ thống nên hiển thị banner gợi ý khi có từ hai check-in MISSED thực tế chưa được xử lý qua Apply replan thành công hoặc có lịch bận ONE_OFF mới tác động đến cửa sổ còn lại của tuần hiện tại.
- **Tiêu chí chấp nhận:**
  - Xuất hiện thanh thông báo (Banner) gợi ý kèm nút bấm "Re-plan ngay".
  - Ghi nhận bền vững các tín hiệu đã xử lý trong lần Apply replan thành công. Tạo/bỏ nháp, run thất bại hoặc stale giữ nguyên mốc. Tín hiệu mới xuất hiện sau snapshot vẫn được xét riêng. Tải lại hoặc khởi động lại đọc cùng trạng thái đã lưu.
  - Phiên đã qua chưa check-in giữ phần việc còn lại theo BR-PROGRESS. Gợi ý theo ngữ cảnh PARTIAL của UC-08 và banner cấp tuần có tiêu chí riêng. Giữ nguyên bản ghi check-in và thống kê hoàn thành.
- **Mức độ ưu tiên:** SHOULD.

**Nguồn và trạng thái:** `docs/requirements_analysis_v0.1.md`, mục 9.7, FR-REPLAN-002; được duyệt. Bổ sung theo [W9-02, owner duyệt 2026-12-24](../system-design/08-decision-register.md#w9-owner-decisions--2026-12-24).
