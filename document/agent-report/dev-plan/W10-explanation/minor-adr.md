# Minor ADR · W10

[Index](../W10-explanation.md) · [Nguồn yêu cầu](requirements.md) · [Thiết kế chờ duyệt lại](detail-design.md)

Nguồn cho cả ba quyết định là chủ dự án, *W10 — Resolve Design Review Findings*, mục 2, ngày **2026-12-24**, đối chiếu `main@f87c773`. Phạm vi duyệt là phương án A của từng câu hỏi. Trạng thái nghiệm thu theo [AC](acceptance-criteria.md).

| ID / ngày / trạng thái | Câu hỏi và phương án | Lý do chọn A và hệ quả |
| --- | --- | --- |
| W10-01 · 2026-12-24 · APPROVED A | Khi phiên cũ thiếu chứng cứ, A trả `INSUFFICIENT_EVIDENCE`, B thử khôi phục từ snapshot lịch sử. | A giữ tính trung thực khi không chứng minh được quyết định gốc. Giữ nguyên cả JSON null qua sao chép, không truy ngược dữ liệu hiện tại. Báo riêng tỷ lệ thiếu của legacy. Trạng thái này không đạt FR-EXPLAIN-001. Thiếu trên phiên mới làm trượt nghiệm thu W10. |
| W10-02 · 2026-12-24 · APPROVED A | A dựng câu bằng mẫu Java tất định lúc đọc, B lấy câu lưu sẵn làm nguồn chính. | A kiểm tra được từng mệnh đề và sửa mẫu mà vẫn giữ revision bất biến. Phải hỗ trợ schema cũ có thể kiểm chứng và kiểm thử lại độ dài. Không cần provider khi đọc. |
| W10-03 · 2026-12-24 · APPROVED A | A bổ sung `weeklyStrategySummary` vào GET revision, B mở endpoint riêng. | A dùng cùng danh sách phiên cho cả hai màn hình, tránh đọc nhầm phiên bản và gọi thêm theo tuần. Client cũ bỏ qua trường mới, client mới phải đọc được máy chủ cũ. |

Kế thừa [D-07](../../../approved-application-docs/system-design/08-decision-register.md). Schema, cách đếm, mẫu câu và ma trận thao tác là chi tiết thiết kế trình duyệt lại. Không còn câu hỏi chặn thiết kế cần chủ dự án chọn phương án riêng.
