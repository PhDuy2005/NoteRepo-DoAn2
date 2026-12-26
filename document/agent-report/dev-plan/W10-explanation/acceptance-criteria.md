# AC · W10

[Index](../W10-explanation.md) · [Truy vết finding](evidence.md) · [Thiết kế](detail-design.md) · [Các phép đo và ca thử](test-plan-report.md)

Các tiêu chí dưới đây chờ kiểm chứng. Phải có đủ mẫu theo E30 để kết luận đạt W10. Kiểm thử triển khai **NOT RUN**.

| ID | Finding và nguồn | Điều kiện đạt | Ca |
| --- | --- | --- | --- |
| AC01 | F01, F03, F05 · R1, R7 · D1, D3 | Mọi lần xếp mới có lời giải thích GROUNDED đúng R1–R2 trên bản gốc và mọi lần đọc bản sao. Phân loại đúng legacy có và thiếu chứng cứ. Báo riêng tỷ lệ hai nhóm, thiếu không được tính đạt FR-EXPLAIN-001. Một lỗi mới làm trượt W10, giữ chính sách công bố lịch. | T01, T02, T03, T04, T10 |
| AC02 | F01, F02, F07, F09 · R6–R7 · D1–D2 | GENERATE hợp lệ chỉ tạo mới, có Active Plan trả 409 REPLAN_REQUIRED, không công bố. REPLAN giữ đúng protected và exact match qua hai chu kỳ Apply rồi Archive. ID, source, facts kể cả null và origin hiệu lực khớp D2.1. Đúng ID và v1 khi tạo mới, không sửa lịch sử hoặc tạo lý do cho hàng đã loại. | T02, T03, T04, T12 |
| AC03 | F02, F07 · R3, R6 · D2.1 | Giữ điều kiện W7 và quyết định gốc khi chỉ đổi ghim. Theo [W10-04 · APPROVED A](minor-adr.md), bản sao giữ nguyên phiên ghi ID cha khi null có audit trực tiếp hợp lệ, giữ ID tường minh đã xác minh hoặc null thiếu audit. Publish, Apply và Archive bác sai raw dù cùng tuple, audit thêm hoặc tham chiếu hỏng. Bản sao tay dùng đúng cha. Lịch sử và số audit giữ nguyên khi sao. Chênh owner, plan, ID, task, giờ, pin hoặc conflicts không được miễn BUSY. Chỉ đổi biểu diễn là NO_CHANGE, không tạo nháp REPLAN. | T02, T03, T04, T12 |
| AC04 | F03, F05, F08, F10 · R1–R3 · D3 | Hạn và số phút đúng theo Instant đầu vào kể cả DST và sau sửa task. zoneId hợp lệ theo ZoneId.of(), khớp revision gốc; bản sao giữ zoneId và Instant hạn gốc khi đổi múi giờ hồ sơ, giá trị sai hoặc không khớp được xử lý an toàn. Giữ nguyên verifier. Sai schema xử lý an toàn từng dòng. Mỗi mệnh đề có đối chứng, tiếng Việt 20–60 từ và 1–2 câu. Không suy quan hệ nhân quả, so sánh ưu tiên, trọng số môn hoặc ý định người dùng từ số liệu. | T01, T02, T03, T05, T09, T10, T11 |
| AC05 | F04, F10 · R1, R4 · D4 | OpenAPI, MockMvc và client đồng nhất hai nhánh 200, envelope, header và lỗi. Factors khớp hai chiều với căn cứ đã hiển thị, mô tả được kiểm riêng. Thiếu chứng cứ trả text null và []. Cô lập đủ khóa. Không đọc trái phép, ghi DB hay gọi LLM. Repository interface sở hữu truy vấn. | T05, T06, T07, T10, T12 |
| AC06 | F04, F10 · R1, R4 · D5 | Hai view chỉ hiển thị câu đúng phiên từ API. Chấp nhận mô tả kèm căn cứ, bác mảng sai D5. Đủ trạng thái thiếu, lỗi, retry, auth và bỏ phản hồi cũ. Không lộ lý do thô, mất dữ liệu form hoặc tự gửi mutation. | T07, T08, T12 |
| AC07 | F04, F06, F08 · R1–R2, R5 · D6 | Trường cộng thêm tương thích hai chiều. Tóm tắt cùng revision giống nhau trên hai view, tối đa 100 từ, đúng trọng tâm, phân bố và gần hạn theo Instant gốc khi đủ dữ kiện. Xử lý rỗng, đồng hạng, thiếu chứng cứ và archive theo D6. | T07, T08, T09, T10 |
| AC08 | F05, F09 · R2, R3, R6, R7 · D1–D6 | Báo từng chỉ số với bằng chứng theo mode, strategy và nhánh, protected chỉ tính ở REPLAN. Loại test phòng vệ GENERATE khỏi coverage tích hợp. Tất cả chỉ số bắt buộc đạt, báo riêng legacy và điểm người đọc. Báo rõ thiếu mẫu, ca bỏ qua và hồi quy W6–W9. | T01, T02, T05, T06, T09, T10, T11, T12 |

Không kết luận đạt nếu thiếu một kiểm tra bắt buộc hoặc có service tự truy vấn. Ghi vi phạm để sửa và kiểm tra lại. [ADR đã duyệt](minor-adr.md) chỉ xác nhận lựa chọn thiết kế.
