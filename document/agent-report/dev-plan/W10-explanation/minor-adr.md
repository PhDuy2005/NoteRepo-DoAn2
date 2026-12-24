# Minor ADR · W10

[Index](../W10-explanation.md) · [Nguồn](requirements.md) · [Hiện trạng](evidence.md)

| ID và trạng thái | Câu hỏi và phương án | Khuyến nghị, hệ quả và nguồn |
| --- | --- | --- |
| W10-01 OPEN | Với lịch cũ thiếu cả hạn, ưu tiên và sở thích, có chấp nhận thông báo thiếu dữ liệu? A. Hiển thị trạng thái riêng. B. Khôi phục từ snapshot lịch sử nếu chứng minh được liên kết, giữ phần còn thiếu chờ xử lý. | Đề xuất A sau khi tận dụng facts cũ hợp lệ (B1–B3). Không dùng dữ liệu hiện tại thay thế. Báo số phiên thiếu riêng, không tính là giải thích đạt R1. Nếu cần B, phải rà khả năng truy nguyên và chi phí trước khi chốt. Chờ chủ dự án quyết định về nghiệm thu lịch cũ. |
| W10-02 PROPOSED | Tạo câu khi đọc hay lưu nguyên văn làm nguồn chính? | Chọn mẫu Java trên facts có phiên bản theo R2–R4. Có thể chỉnh câu mà không sửa revision. Cần giữ bộ đọc định dạng cũ. Không thêm phụ thuộc provider. |
| W10-03 PROPOSED | Đưa chiến lược tuần vào GET revision hay thêm endpoint? | Chọn trường tùy chọn trên revision (B4–B5), dùng chung active và draft. Cần kiểm thử client cũ và tránh lẫn với tiến độ W8. R5 vẫn trong scope. |

Quy tắc D-07 đã có trong [sổ quyết định](../../../approved-application-docs/system-design/08-decision-register.md). W10 kế thừa quy tắc đó. Khi chủ dự án chốt lựa chọn mới, ghi nguồn và ngày tại dòng tương ứng.
