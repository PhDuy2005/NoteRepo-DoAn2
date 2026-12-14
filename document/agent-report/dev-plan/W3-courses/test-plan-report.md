# W3 — Test Plan và Test Report

[Chỉ mục W3](../W3-courses.md) · [AC](acceptance-criteria.md) · [Thiết kế](detail-design.md)

## Test Plan

Chuẩn bị hai sinh viên A và B có hồ sơ riêng, một tài khoản chưa có hồ sơ và vai trò ADMIN. Dùng dữ liệu giả lập, hai tab của A và phiên trình duyệt riêng của B. Chỉ chạy kiểm thử ghi trên MySQL thử nghiệm cô lập.

| ID | Kịch bản và kết quả mong đợi |
|---|---|
| T01 | Unit test độ dài tên 0/1/160/161, mã 32/33, giảng viên 120/121 sau trim. Thử null, bỏ trường, màu chữ hoa/thường, thiếu #, sai độ dài và ký tự ngoài hex. Phân biệt PATCH bỏ qua với xóa giá trị. |
| T02 | MySQL mới và nâng từ V4 đã có dữ liệu. Đối chiếu Flyway history, FK, unique ghép, index, dữ liệu hồ sơ và lịch bận trước/sau. Review diff service và repository, ghi file và dòng nếu có truy vấn ngoài interface. |
| T03 | Gọi đủ sáu API. Tạo tên trùng, hai owner cùng mã, đọc trang size 1/100, từ chối 0/101 và page âm. Kiểm tra DTO, tổng số, lọc lưu trữ, PATCH từng trường, JSON lạ và sửa sau lưu trữ. |
| T04 | Thiếu token → 401, ADMIN đơn thuần → 403, thiếu hồ sơ theo W3-03 → 404. B dùng ID, fingerprint và key của A, đối chiếu lỗi với ID không tồn tại. Kiểm tra cả tổng số phần tử và DB của A. |
| T05 | Gửi thiếu/sai If-Match, lặp cùng lệnh sau mất phản hồi, đổi payload cùng key. Chạy PATCH đồng thời với sửa hồ sơ hoặc lịch bận cùng version. Kiểm tra 428/400/409 theo từng trường hợp. Gây lỗi ghi receipt trong test để kiểm tra rollback. |
| T06 | So snapshot trước/sau preview, hủy, thiếu confirm, tráo dấu giữa hai môn, sửa ở tab khác rồi xác nhận cũ. Xem lại và xác nhận mới, replay sau lưu trữ. Đối chiếu archived_at, input_version và số receipt. |
| T07 | Vitest và browser tại /courses. Kiểm tra rỗng, thêm, sửa, tải lại, trang cuối, hủy, xác nhận, lỗi mạng, stale, đổi tài khoản lúc đang tải. Mở task và lịch mẫu kiểm tra liên kết. Lưu ảnh và HTTP đã che thông tin nhạy cảm. |
| T08 | W4 thử môn có task chưa xong, chỉ có task hoàn thành, thêm task giữa preview và confirm, gán task cho môn đã lưu trữ hoặc khác chủ. Khi có lịch thử phiên đang chạy, tương lai chưa check-in, lịch sử đã check-in và draft cũ. Đối chiếu từng thay đổi theo [D-09 sau khi chốt](minor-adr.md). |

### Lệnh dự kiến

- Theo [CI backend](../../../../.github/workflows/backend-ci.yml), chuẩn bị Java 21, cấu hình DB_URL, DB_USERNAME, DB_PASSWORD, JWT_SECRET_BASE64 và SPRING_PROFILES_ACTIVE=test. Kiểm tra datasource thực tế trước khi chạy. Trong `BE/EduMate/EduMate` chạy `.\gradlew.bat --no-daemon clean check bootJar`. Thu log Flyway, JUnit, Checkstyle, PMD và JaCoCo.
- Trong [FE](../../../../FE/package.json) chạy lần lượt `npm.cmd ci`, `npm.cmd run type-check`, `npm.cmd test`, `npm.cmd run build`.
- Với schema riêng cho browser chạy `.\gradlew.bat bootRun` ở backend và `npm.cmd run dev` ở FE. Xác minh FE đang gọi đúng API. Ghi rõ commit, môi trường, lệnh, HTTP và đối chiếu DB theo từng ca.

## Test Report

Kết quả PASS, FAIL và NOT RUN theo từng ca nằm trong [Test Report của dev-note](../../dev-note/W3-courses/test-plan-report.md#test-report).
