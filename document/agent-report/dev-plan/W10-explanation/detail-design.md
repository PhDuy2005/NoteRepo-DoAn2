# Detail Design · W10

[Index](../W10-explanation.md) · Các chi tiết kỹ thuật dưới đây là đề xuất theo [R1–R5](requirements.md) và [B1–B5](evidence.md).

## 1. Lưu căn cứ tại thời điểm ra quyết định

Dùng chung bộ tạo dữ kiện Java sau khi xác thực phân bổ, trong giao dịch ghi phiên bản. Tận dụng cột JSON hiện có, chưa đề xuất migration. Dùng mã cho phép và schemaVersion, liên kết bằng dòng plan_session của đúng owner, plan, revision, logicalSessionId. Đối chiếu taskId, startAt, endAt với dòng lưu. Lưu deadlineAt theo instant, zoneId, durationMinutes, minutesBeforeDeadline và buổi ưu tiên tại thời điểm quyết định nếu biết. Trường thiếu khác với giá trị false. Giữ trường tương thích cho client cũ, chỉ sinh text từ mẫu đã kiểm chứng. Bỏ qua diễn giải tự do từ provider.

| Luồng | Cách ghi và đọc |
| --- | --- |
| Generate, kể cả fallback (B1) | Từ snapshot và kết quả đã qua verifier, lấy hạn đúng task. Với phiên được giữ nguyên, ghi căn cứ giữ giờ và sử dụng bằng chứng gốc nếu có. Không gán việc chọn giờ cho lần chạy mới. |
| Thêm, đổi, thay thế thủ công (B2) | Chuyển dữ kiện task đã xác thực qua [Prepared](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ManualSessionService.java) tới publisher. Tính lại theo giờ mới, kể cả khi có xác nhận xung đột. So sánh dòng trước và sau để phân biệt chỉ đổi ghim với đổi giờ. Không tự gán ý định cho sinh viên. |
| Replan, Apply, archive (B3) | Nhánh tạo phiên mới trong ReplanIdentity dùng bộ tạo chung. Giữ nguyên source, facts, override và ID của dòng sao chép theo W9. Không sửa JSON cũ khi đọc hoặc Apply. Phiên bị xóa không xuất hiện trong bản mới. |

## 2. Kiểm chứng trước khi dựng câu

1. Tính lại thời lượng từ hai đầu phiên và khoảng cách có dấu từ cuối phiên đến hạn. Đối chiếu số phút đã lưu. Hạn bằng giờ kết thúc dùng “đúng hạn”, âm dùng “sau hạn”. Loại căn cứ mâu thuẫn. Không khẳng định rảnh nếu chỉ biết giờ học, đặc biệt khi có override.
2. Chỉ nói giờ **bắt đầu** khớp sở thích nếu kiểm tra được bằng buổi và múi giờ đã lưu theo B2. Không tra profile hay hạn hiện tại để giải thích quyết định cũ. Với JSON cũ đúng định dạng B1, dùng hạn và thời lượng nếu kiểm chứng được, bỏ qua text và cờ sở thích thiếu ngữ cảnh.
3. Ưu tiên mẫu có khoảng cách đến hạn. Phân biệt quan sát với nguyên nhân. Nếu có dữ kiện so sánh từ chính bước chọn giữa các phương án khả thi, kiểm tra hạn rồi mới xét độ quan trọng khi bằng hạn theo R3. Không suy diễn từ thứ tự hiển thị, số phiên hay điểm đánh giá. Thiếu đối chứng thì bỏ câu so sánh. Chỉ nêu số phiên cùng công việc khi đếm theo đúng bản đang xem.
4. Mỗi mẫu có 1–2 câu. Chuẩn hóa khoảng trắng, đếm cụm phân cách bằng khoảng trắng, tính giờ và số như một cụm. Nếu mẫu dài, bỏ câu phụ rồi kiểm tra lại R2. Không cắt giữa câu. Ví dụ cho phiên 19:00–20:00, hạn 22:00 cùng ngày và ưu tiên buổi tối, “Phiên học kéo dài 60 phút và kết thúc trước hạn nộp 2 giờ. Giờ bắt đầu nằm trong buổi tối bạn ưu tiên.”
5. Nếu thiếu mọi căn cứ R1, trả trạng thái thiếu dữ kiện theo [W10-01](minor-adr.md). Với dữ liệu mới, coi đây là lỗi nghiệm thu. Không chặn xem lịch hay thay đổi kết quả lập lịch.

## 3. API chỉ đọc và tóm tắt tuần

Theo R4, dùng `GET /api/v1/plans/{planId}/revisions/{revisionId}/sessions/{logicalSessionId}/explanation`. Controller nhận ID dương, lấy owner từ CurrentUser. ExplanationService chỉ đọc, dùng repository interface kiểm tra đủ bốn khóa theo quyền đọc revision hiện hành (B4), kể cả khi cùng logicalSessionId tồn tại qua nhiều bản. Không tự chuyển sang active. Không viết truy vấn trong service.

Đề xuất `200 data = {planId, revisionId, logicalSessionId, status, text, factors}` trong envelope chung, giữ X-Input-Version. GROUNDED có text và danh sách mã yếu tố đã kiểm chứng. INSUFFICIENT_EVIDENCE có text null, factors rỗng. Không trả snapshot, prompt, dữ liệu chủ khác hay raw JSON. Theo [quy ước lỗi](../../../approved-application-docs/system-design/04-api-contract.md), ID sai định dạng trả 400, chưa đăng nhập 401, thiếu quyền 403, sai quan hệ hoặc khác chủ cùng trả 404 RESOURCE_NOT_FOUND. Không gọi LLM hoặc ghi dữ liệu.

Đề xuất thêm `weeklyStrategySummary: string | null` ở data của GET revision, tách khỏi summary số liệu hiện có. Tính một lần từ các phiên của bản đó. Nhóm theo taskId, cộng phút dự kiến, đếm số phiên và số ngày theo múi giờ kế hoạch nếu có. Mô tả cách phân bổ, chẳng hạn “Tuần này có 6 phiên cho 3 công việc. Công việc chiếm nhiều thời gian nhất được chia thành 3 phiên, tổng cộng 150 phút.” Khi đồng hạng chỉ nêu số liệu chung. Không dùng số phút thực học, không suy ra độ quan trọng. Không có phiên thì trả null. Kiểm tra giới hạn R5.

## 4. Giao diện (B5)

- Đầu lịch `/calendar` và đầu phần xem nháp `/planner` hiển thị tóm tắt đúng revision. Giữ cảnh báo thiếu thời gian và diff riêng. Không gọi API giải thích cho từng thẻ lúc tải tuần.
- Chọn phiên → “Tại sao?” trong chi tiết hoặc thẻ xem nháp → dùng AiExplanationPanel trong hộp thoại hiện có. Phần chỉnh sửa ghi rõ đây là giờ đã lưu, không diễn giải giờ đang nhập. Thay các chỗ tự ghép raw text trong chế độ API. Giữ mock tách biệt.
- Hiện “Đang tải lý do…”, “Chưa đủ dữ liệu để giải thích giờ học này.” hoặc lỗi có “Thử lại”. Với 401 theo luồng đăng nhập, 404 đề nghị tải lại lịch. Đóng bằng nút hoặc Escape, trả focus về nút mở và giữ nội dung đang sửa.
- Khi đổi tuần, đổi phiên, Apply, chỉnh sửa, đăng xuất hoặc đóng, hủy hoặc bỏ kết quả cũ theo lượt yêu cầu và bộ ID. Không tự Apply, không ghi tiến độ.
