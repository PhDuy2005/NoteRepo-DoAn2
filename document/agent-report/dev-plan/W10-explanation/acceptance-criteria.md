# AC · W10

[Index](../W10-explanation.md) · [Truy vết finding](evidence.md) · [Thiết kế](detail-design.md) · [Các phép đo và ca thử](test-plan-report.md)

Các tiêu chí dưới đây chờ kiểm chứng. Phải có đủ mẫu theo E30 để kết luận đạt W10.

| ID | Finding và nguồn | Điều kiện đạt | Ca |
| --- | --- | --- | --- |
| AC01 | F01, F03, F05 · R1, R7 · D1, D3 | Mọi lần xếp mới có lời giải thích GROUNDED đúng R1–R2 trên bản gốc và mọi lần đọc bản sao. Phân loại đúng legacy có và thiếu chứng cứ. Báo riêng tỷ lệ hai nhóm, thiếu không được tính đạt FR-EXPLAIN-001. Một lỗi mới làm trượt W10, giữ chính sách công bố lịch. | T01, T02, T03, T04, T10 |
| AC02 | F01, F02 · R6–R7 · D1–D2 | Hai chu kỳ Replan → Apply rồi Archive giữ đúng ID, source, facts, override của mọi dòng khớp và bảo vệ. JSON null vẫn null. Đúng ID và v1 khi tạo mới, không đổi lịch sử, không tạo lý do cho dòng đã loại. | T02, T03, T04 |
| AC03 | F02 · R3, R6 · D2 | Ghim và bỏ ghim sau đổi sở thích hoặc hạn giữ nguyên căn cứ quyết định. Thêm, đổi giờ, thay task theo đúng ID W7 và dữ kiện mới. Xung đột phải qua xác nhận và audit hợp lệ, không làm mất nguồn kể cả khi sao tiếp. | T02, T03, T04, T12 |
| AC04 | F03, F05 · R1–R3 · D3 | Các biến thể sai schema thất bại an toàn từng dòng. Từng nhận định có đối chứng, tiếng Việt 20–60 từ và 1–2 câu. Không suy quan hệ nhân quả, so sánh ưu tiên, trọng số môn hoặc ý định người dùng từ số liệu. | T01, T05, T10, T11 |
| AC05 | F04 · R4 · D4 | OpenAPI, MockMvc và client đồng nhất hai nhánh 200, envelope, header và lỗi. Cô lập đủ khóa. Không có lượt đọc trái phép, ghi DB hay gọi LLM. Repository interface sở hữu truy vấn. | T06, T07, T12 |
| AC06 | F04 · R1, R4 · D5 | Hai view chỉ hiển thị câu đúng phiên từ API. Đủ trạng thái thiếu, lỗi, retry, auth và bỏ phản hồi cũ. Không lộ lý do thô, mất dữ liệu form hoặc tự gửi mutation. | T07, T08, T12 |
| AC07 | F06, F04 · R5 · D6 | Trường cộng thêm tương thích hai chiều. Tóm tắt cùng revision giống nhau trên hai view, tối đa 100 từ, đúng trọng tâm, phân bố và gần hạn khi đủ dữ kiện. Xử lý rỗng, đồng hạng, thiếu chứng cứ và archive theo D6. | T07, T08, T09 |
| AC08 | F05 · R2, R3, R6, R7 · D1–D6 | Từng chỉ số có số đếm, kết luận, bằng chứng theo từng chiến lược và nhánh. Tất cả chỉ số bắt buộc đạt, báo riêng legacy và điểm người đọc. Báo rõ thiếu mẫu, ca bỏ qua và kết quả hồi quy W6–W9. | T01, T02, T05, T06, T09, T10, T11, T12 |

Không kết luận đạt nếu thiếu một kiểm tra bắt buộc hoặc có service tự truy vấn. Ghi vi phạm để sửa và kiểm tra lại. [ADR đã duyệt](minor-adr.md) chỉ xác nhận lựa chọn thiết kế.
