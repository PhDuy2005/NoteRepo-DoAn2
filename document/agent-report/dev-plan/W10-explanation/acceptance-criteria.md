# AC · W10

[Index](../W10-explanation.md) · [Yêu cầu](requirements.md) · [Thiết kế](detail-design.md) · [Ca kiểm thử](test-plan-report.md)

| ID | Điều kiện đạt | Kiểm thử |
| --- | --- | --- |
| AC01 · R1–R3 | Mỗi phiên mới do hệ thống xếp có ít nhất một căn cứ hợp lệ. 100% nhận định khớp dữ kiện, 1–2 câu tiếng Việt tự nhiên, 20–60 từ. Không trọng số môn, không bịa quan hệ ưu tiên. | T01, T02 |
| AC02 · R1–R3 | Phiên thêm, đổi giờ, ghim và thay thế phản ánh đúng thao tác và căn cứ. Đổi sở thích hoặc hạn sau đó không làm thay đổi lời giải thích của bản cũ. | T02, T04 |
| AC03 · R3–R4 | Replan sinh mới có facts. Dòng giữ lại bảo toàn định danh và dữ kiện. Apply và archive không làm sai nguồn gốc. Thiếu chứng cứ được thống kê riêng theo W10-01. | T02, T03 |
| AC04 · R4 | GET chỉ trả đúng bộ khóa được phép, đúng envelope và lỗi. Đọc lặp ổn định, không phát sinh ghi hoặc gọi provider. Truy vấn chỉ khai báo ở repository interface. | T03, T07 |
| AC05 · R1, R4 | Mở và đóng giải thích trên lịch và nháp, phân biệt tải, lỗi và thiếu dữ kiện. Không hiện phản hồi cũ hoặc làm mất giờ đang sửa. | T05, T06 |
| AC06 · R5 SHOULD | Tóm tắt ở đầu tuần đúng bản, tối đa 100 từ, khớp phút và số phiên dự kiến. Tuần trống không có nội dung bịa. | T04–T06 |
| AC07 · R2–R4 | E30 có bằng chứng kiểm tra nội dung và độ dễ hiểu. Hồi quy W6–W9 không có lỗi mới, báo riêng các ca bỏ qua. | T04, T06, T07 |

Tất cả đang chờ kiểm chứng. Không kết luận đạt toàn bộ khi W10-01 chưa có quyết định hoặc còn vi phạm kiến trúc.
