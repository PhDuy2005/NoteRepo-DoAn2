# Minor ADR · W10

[Index](../W10-explanation.md) · [Nguồn yêu cầu](requirements.md) · [Thiết kế chờ duyệt lại](detail-design.md)

Nguồn cho W10-01–03 là chủ dự án, *W10 — Resolve Design Review Findings*, mục 2, ngày **2026-12-24**, đối chiếu `main@f87c773`. Phạm vi duyệt là phương án A của từng câu hỏi. Trạng thái nghiệm thu theo [AC](acceptance-criteria.md).

| ID / ngày / trạng thái | Câu hỏi và phương án | Lý do chọn A và hệ quả |
| --- | --- | --- |
| W10-01 · 2026-12-24 · APPROVED A | Khi phiên cũ thiếu chứng cứ, A trả `INSUFFICIENT_EVIDENCE`, B thử khôi phục từ snapshot lịch sử. | A giữ tính trung thực khi không chứng minh được quyết định gốc. Giữ nguyên cả JSON null qua sao chép, không truy ngược dữ liệu hiện tại. Báo riêng tỷ lệ thiếu của legacy. Trạng thái này không đạt FR-EXPLAIN-001. Thiếu trên phiên mới làm trượt nghiệm thu W10. |
| W10-02 · 2026-12-24 · APPROVED A | A dựng câu bằng mẫu Java tất định lúc đọc, B lấy câu lưu sẵn làm nguồn chính. | A kiểm tra được từng mệnh đề và sửa mẫu mà vẫn giữ revision bất biến. Phải hỗ trợ schema cũ có thể kiểm chứng và kiểm thử lại độ dài. Không cần provider khi đọc. |
| W10-03 · 2026-12-24 · APPROVED A | A bổ sung `weeklyStrategySummary` vào GET revision, B mở endpoint riêng. | A dùng cùng danh sách phiên cho cả hai màn hình, tránh đọc nhầm phiên bản và gọi thêm theo tuần. Client cũ bỏ qua trường mới, client mới phải đọc được máy chủ cũ. |

Kế thừa [D-07](../../../approved-application-docs/system-design/08-decision-register.md). Các lựa chọn W10-01–03 giữ trạng thái APPROVED.

## W10-04 · F07 · APPROVED A · 2026-12-25

Ngày 25/12/2026, review độc lập *W10 — Final Design Revision* trên `497d182` yêu cầu bảo toàn audit. Câu hỏi thiết kế là có cho phép chuẩn hóa duy nhất biểu diễn origin ngầm trên bản sao hay không. [W9 §4 trước sửa đổi](../W9-replan/detail-design.md) tại `df8d886` yêu cầu chép nguyên trường kể cả protected. Với audit tại A và trường null, sao null sang B khiến validator tìm audit tại B. Ghi A vào B lại trượt so sánh trường vật lý tại Apply. Đổi writer tạo audit mới cũng không giải quyết hàng MANUAL đã lưu.

- **A · chủ dự án chọn**. Cho phép đúng chuyển tiếp raw null có audit tại A → ID A trên bản sao trực tiếp theo [D2](detail-design.md). Giữ nguyên origin tường minh và null thiếu audit. Kiểm đúng giá trị phải ghi từ base, cả khi Apply. Dùng origin hiệu lực cho so sánh thay đổi và kiểm quyền riêng theo W7. Áp dụng cùng biểu diễn cho Archive và bản sao tay. Không đổi W9-03 về ghép ID, protected, dữ kiện, điều kiện Apply hay quyền miễn trừ.
- **B · không chọn, giữ nguyên so sánh vật lý**. Hoãn F07 và triển khai W10 đến khi có thiết kế khác lưu được liên kết bất biến cho cả legacy. Không thể suy ra audit bị mất từ các phiên cùng giờ.

**Nguồn quyết định.** Chủ dự án, *W10 — Mandatory Design Review Gate*, 25/12/2026, duyệt A tại `df8d886`. [Sửa đổi W9](../W9-replan/minor-adr.md) chỉ áp dụng cho trường `override_origin_allocation_id` trên bản sao và phép đối chiếu tương ứng trong [D2.1](detail-design.md). [Cổng triển khai](../W10-explanation.md) vẫn chờ review độc lập và lệnh triển khai riêng.
