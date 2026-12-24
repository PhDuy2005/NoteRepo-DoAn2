# Test Plan / Report · W10

[Index](../W10-explanation.md) · [AC](acceptance-criteria.md) · [E30 và thước đo](../../../approved-application-docs/system-design/07-evaluation-strategy.md)

## Test Plan

Dùng MySQL test riêng, JVM UTC, hai tài khoản giả lập A/B, FE kết nối API thật cho T06. Cố định tuần và đồng hồ cho fixture. Ghi ID kế hoạch, phiên bản và phiên học để kiểm tra chéo từng bước.

| ID | Ca dự kiến và kết quả mong đợi |
| --- | --- |
| T01 | Unit test mẫu và validator. Phiên 19:00–20:00 hạn 22:00 phải có 60 phút và cách hạn 120 phút. Thử kết thúc đúng hạn, sau hạn, qua ngày, mốc 04:59/05:00, 11:59/12:00, 17:59/18:00. Kiểm tra biên 19/20/60/61 từ, 1/2/3 câu, hai hạn khác nhau, đồng hạn và thiếu đối chứng. Loại text lạ, mã lạ, phút sai và nhận định vượt dữ kiện. |
| T02 | Tích hợp generate qua các chiến lược W6 với provider giả lập, gồm fallback. Apply → thêm, sửa, chỉ ghim, thay thế, xác nhận xung đột → replan giữ phiên và tạo mới → Apply → archive. So bản ghi từng bước, gồm ID, source, override và facts. Dữ liệu cũ null, thiếu trường hoặc sai kiểu không làm hỏng cả tuần. |
| T03 | MockMvc và MySQL. So 200 với revision được phép, 400 ID không hợp lệ, 401/403, 404 khi B dùng ID của A hoặc trộn plan/revision/session. Gọi hai lần, so dữ liệu trước và sau, kiểm tra không có lần gọi model. Cùng logical ID ở hai revision trả đúng giờ mỗi bản. |
| T04 | E30. Lưu câu của bản R có giờ bắt đầu khớp buổi tối đã chọn với fixture T01. Đổi sở thích sang sáng và thay hạn, đọc lại R phải giữ nguyên. Tạo bản R′ chỉnh sang sáng, xác nhận ghi rõ thao tác và không còn lý do buổi tối. So từng câu với facts, người đọc chỉ ra căn cứ và phân biệt thao tác tay. Với tuần trống, đồng hạng, nháp khác active, kiểm tra tổng phút, số phiên, 100/101 từ và tính độc lập với check-in. |
| T05 | Vitest cho client, panel và hai view. Giả lập A trả sau B, đóng rồi mở lại, đổi tuần, Apply, 401/404, thiếu facts, lỗi mạng và thử lại. Kết quả đến muộn bị bỏ qua, không tự gửi mutation hoặc tải hàng loạt. |
| T06 | Trình duyệt desktop và mobile với API thật. Mở /planner → xem nháp → Tại sao? → đóng → Apply có xác nhận → /calendar → chọn phiên → Tại sao?. Kiểm tra tóm tắt, nội dung E30, bàn phím, focus, tràn chữ, giữ form và log mạng. Lưu ảnh đã che dữ liệu và ID đối chiếu. |
| T07 | Chạy toàn bộ gate dưới đây. Rà diff Java, truy vấn phải ở repository interface. Kiểm tra hồi quy sinh lịch, sửa, check-in, lập lại lịch và Apply. |

Lệnh dự kiến từ thư mục gốc, theo [gate W9](../../dev-note/W9-replan/test-plan-report.md). Dừng và ghi nhận nếu từng lệnh lỗi.

```powershell
Push-Location BE/EduMate/EduMate
.\gradlew.bat --no-daemon clean check bootJar
Pop-Location
Push-Location FE
npm.cmd test
npm.cmd run build
Pop-Location
```

## Test Report

**NOT RUN · T01–T07.** Đây là kế hoạch trước triển khai. Khi có kết quả, ghi từng PASS, FAIL hoặc NOT RUN trong dev-note cùng lệnh thực tế, môi trường, số ca bỏ qua, bằng chứng và giới hạn. Tách kiểm tra tự động, đánh giá của người đọc và trình duyệt thật.
