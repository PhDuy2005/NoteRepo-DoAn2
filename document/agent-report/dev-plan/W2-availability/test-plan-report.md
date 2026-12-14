# W2 — Test Plan/Report

[Chỉ mục](../W2-availability.md) · [AC và nguồn](acceptance-criteria.md) · [Chiến lược E02/E03/E21](../../../approved-application-docs/system-design/07-evaluation-strategy.md)

## Test Plan

Các lệnh và kịch bản dưới đây dự kiến chạy sau triển khai. Dùng hai tài khoản sinh viên mô phỏng A/B, một tài khoản chưa có hồ sơ và đồng hồ cố định trong tuần bắt đầu thứ Hai 14/12/2026. Áp dụng [W2-01 đến W2-04](minor-adr.md) và các giả định kỹ thuật trong [thiết kế](detail-design.md).

### Kịch bản và kết quả kỳ vọng

| ID · lớp | Thao tác | Kết quả kỳ vọng |
|---|---|---|
| T01 · Unit · AC02/03 | E02, nghỉ 23–07 giờ theo giờ Việt Nam. Ban đầu chưa có khung. Thêm thứ Hai lặp 09–11 giờ, riêng ngày 14/12 thêm 10–12 giờ đã xác nhận và 06–08 giờ. | Ban đầu 7 × 960 = 6.720 phút. Ngày 14 còn [08,09) và [12,23) tức 720 phút. Tuần này còn 6.480 phút (108 giờ), tuần kế còn 6.600 phút (110 giờ). Đảo thứ tự đầu vào cho kết quả giống nhau. |
| T02 · Unit · AC02/03 | E03, bận 08–09 và 10–11 giờ. Thêm 11–12 giờ. Thử cả ngày [0,1440), cả tuần kín, khung Chủ nhật kết thúc 1440 và thứ Hai kế tiếp bắt đầu 0. | Giữ nguyên 60 phút 09–10 giờ, không chèn đệm. Hai khung tiếp giáp không báo trùng. Ngày/tuần kín có 0 phút và danh sách rỗng. Không đếm hai lần ở biên tuần. |
| T03 · MVC/MySQL · AC01/02/06 | Kiểm tra cả tạo và sửa với tên trắng, sai thứ, thiếu hoặc đồng thời có thứ và ngày, phút âm, 1441, giờ bằng nhau, 22–02 giờ. Đọc tuần sai ngày bắt đầu. Thử thiếu JWT, thiếu hồ sơ và dùng ID của B với token A. | Lỗi theo [hợp đồng](../../../approved-application-docs/system-design/04-api-contract.md), không thay đổi dữ liệu. Không tiết lộ khung của B qua danh sách, slot, lỗi, receipt hay thao tác sửa/xóa. |
| T04 · MySQL/API · AC04/07 | E21, kiểm tra lặp–lặp, một lần–một lần cùng ngày và khác ngày, lặp–một lần theo cả hai thứ tự tạo, kể cả ngoại lệ khác tuần cùng thứ. Thử sửa chính khung, đổi payload, chỉ gửi cờ, thay đổi tập xung đột trước xác nhận. | Chỉ cảnh báo khi có lần xuất hiện giao nhau với khung khác. 409 BUSY_CONFLICT nêu đúng xung đột. Không ghi khi thiếu hoặc sai xác nhận. Gửi lại lệnh gốc với fingerprint còn hiệu lực, cờ xác nhận và key mới chỉ ghi một lần. Sửa/xóa sau đó không đổi snapshot audit. |
| T05 · MySQL/API · AC06/07 | Hai transaction cùng version ghi khung giao nhau. Đua cập nhật W1 với sửa W2. Thử thiếu If-Match khi sửa/xóa, thiếu key khi tạo/xóa, retry sau mất phản hồi, dùng lại key với payload khác. Gây lỗi ghi audit hoặc receipt trong test. | Chỉ một thay đổi từ cùng version được ghi, bên còn lại phải tải lại. Từ chối thiếu header bắt buộc. Replay hợp lệ trả kết quả cũ, key đổi payload trả 409. Lỗi ghi làm rollback cả khung, version, audit và receipt. |
| T06 · DB/review · AC08 | Chạy Flyway trên schema trống và schema V3 có profile + receipt. Thử FK sai owner, kind/ngày không hợp lệ, kiểm tra mã repository/service và schema. | Upgrade bảo toàn dữ liệu và replay W1. DB từ chối vi phạm constraint. Không lưu bảng slot, không truy vấn trực tiếp từ service. |
| T07 · Vue/browser · AC01–07 | Tạo/sửa/xóa qua lưới, đổi tuần, tải lại, đăng xuất/đăng nhập, bận nhanh ngày/buổi rồi bỏ, sửa lại hoặc hủy cảnh báo rồi xác nhận. Dùng hai tab, mô phỏng lỗi mạng, trả response tuần/tài khoản cũ sau response mới. | Lưới và tổng giờ khớp API sau mỗi bước, ngoại lệ không sửa mẫu, lỗi không báo lưu thành công. Không áp dữ liệu cũ hay tự xác nhận. Kiểm tra FE gửi version cả lúc tạo. |
| T08 · Unit/MySQL/API/Vue/browser · AC03/06–09 | Kiểm tra mặc định sau nâng V3 và tạo mới, replay receipt W1, PATCH chỉ một mốc và cả cặp. Đổi 23:00–07:00 thành 24:00–06:00, đăng nhập lại. Thử 23:00–05:00, 24:00–05:59, phút 1441, giờ đi ngủ 01:00 hôm sau, null và lệnh cũ từ tab khác. | Tuần trống mặc định 112 giờ, ngủ đúng 6 tiếng còn 126 giờ. Với 24:00–06:00, ngày nào cũng rảnh [06:00,24:00), kể cả thứ Hai và Chủ nhật. Thêm khung 05:00–07:00 một lần thì tuần còn 125 giờ. Chỉ tăng version một lần mỗi lần lưu thành công. Từ chối lịch ngủ sai ở UI/API và kiểm tra CHECK độc lập. Tab cũ nhận 409, tài khoản khác không đổi. |

### Lệnh dự kiến và bằng chứng

1. Theo [CI backend](../../../../.github/workflows/backend-ci.yml), chuẩn bị Java 21, MySQL cô lập, biến DB_URL, DB_USERNAME, DB_PASSWORD, SPRING_PROFILES_ACTIVE=test và JWT_SECRET_BASE64 tạm. Xác minh datasource thực tế và guard trước cleanup, thử override sai trên môi trường cô lập. Trong `BE/EduMate/EduMate` chạy `.\gradlew.bat --no-daemon clean check bootJar`. Lưu log migration, JUnit, Checkstyle, PMD, JaCoCo và kết quả review truy vấn.
2. Trong [FE](../../../../FE/package.json) chạy lần lượt `npm.cmd ci`, `npm.cmd run type-check`, `npm.cmd test`, `npm.cmd run build`. Lưu exit code và báo cáo Vitest.
3. Với schema thử nghiệm riêng cho browser, chạy `.\gradlew.bat bootRun` trong backend và `npm.cmd run dev` trong FE với API trỏ đúng backend thử nghiệm. Ghi riêng bước browser, HTTP đã che thông tin nhạy cảm, ảnh lưới tuần và đối chiếu DB. E03/E21 chỉ kiểm tra khoảng rảnh và xung đột khung bận ở W2. Phiên học, pin và replan thuộc [các mốc sau](../../../approved-application-docs/system-design/06-implementation-roadmap.md).

## Test Report

**NOT RUN** — Chưa chạy kiểm thử triển khai W2. Khi có kết quả, ghi trong dev-note W2 theo từng ID và từng lớp với SHA, môi trường, lệnh thực tế, dữ liệu đầu vào, kỳ vọng, kết quả, PASS/FAIL/NOT RUN, bằng chứng và lý do nếu bị chặn.
