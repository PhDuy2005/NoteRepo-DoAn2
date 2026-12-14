# W3 — Test Plan và Test Report

[Chỉ mục kết quả](../W3-courses.md) · [Kế hoạch T01–T08](../../dev-plan/W3-courses/test-plan-report.md) · [AC](acceptance-criteria.md)

## Test Plan

Phạm vi và kết quả mong đợi nằm trong [kế hoạch kiểm thử](../../dev-plan/W3-courses/test-plan-report.md#test-plan). QA dùng dữ liệu giả lập và schema tách với suite có cleanup.

## Test Report

Working tree W3 trên `feat/w2-availability@261cc33`, Java 21, MySQL 8.0.45 và Node 22. Kết quả từng môi trường được ghi riêng.

| Lượt | Kết quả |
|---|---|
| Backend lượt đầu | JUnit **PASS** 113/113. Full gate **FAIL** do 10 vi phạm PMD main và 2 vi phạm PMD test. Luna tách kiểm tra đầu vào và giảm độ phức tạp trong domain/service. |
| Backend sau sửa | **PASS** `.\gradlew.bat --no-daemon clean check bootJar` tại `BE/EduMate/EduMate`, exit 0, 13 task. JUnit 116 ca, 0 lỗi và 0 bỏ qua. Checkstyle, PMD, JaCoCo và bootJar đạt. MySQL test `127.0.0.1:23307/edumate_test`, credential lấy từ môi trường. JAR SHA-256 `E496EF005E828D1468798CB2E0307284A24635213BAD11467C2DE3DA5134D599`. |
| Frontend sau sửa | `npm.cmd ci`, `npm.cmd run type-check`, `npm.cmd test` và `npm.cmd run build` **PASS**, 128 ca trên 21 file. `npm ci` ghi audit 8 moderate và 2 critical trong dependency hiện hữu. |
| Trình duyệt ứng viên | Run `302f8c3d` **PASS** 9/9 ca sau khi sửa FE, trên MySQL `127.0.0.1:23308/w3browser`, Vite `:5173` và API `:8080`. JAR SHA-256 `0889E5C54C10C268ECC31404164050D484A5BAD142C59E3E44F43FA08C489FEF`. Flyway V1–V5 và health **PASS**. |
| Trình duyệt sau refactor backend | Run `0fcbe1c2` **PASS** 9/9, exit 0 trên JAR `E496EF005E828D1468798CB2E0307284A24635213BAD11467C2DE3DA5134D599`. Đã kiểm tạo/sửa, reload, stale, phân trang, hủy, replay tạo/sửa/lưu trữ khi mất phản hồi và thông báo tiếng Việt. Đối chiếu MySQL của run chính có version 25, 21 course, 1 bản ghi đã lưu trữ và 25 receipt. |
| Thông báo FE | Lượt đầu **FAIL** vì hai banner hiện `PROFILE_REQUIRED` và thông báo tiếng Anh khi xem tác động gặp 503. Kiểm lại cả hai banner trong run `302f8c3d`, **PASS**. |
| Đổi tài khoản | Run `b8a07656` **PASS** khi đối chiếu danh mục của B sau khi đổi từ A. Việc nhận response cũ ở browser chưa kiểm chứng được, vì browser không phát sự kiện nhận response cho request đã giữ. Vitest **PASS** ca phản hồi muộn sau đổi danh tính. |
| Bản demo | **PASS** tạo môn, xác nhận môn có trong bộ chọn task và lịch hiển thị. Vitest **PASS** kiểm liên kết UUID của task và phiên mẫu. |
| QA API độc lập | **PASS** 33/33 ca trong `api-results.json`, gồm replay sau khởi động lại. Dùng JAR sau refactor, API `127.0.0.1:18783` và MySQL `127.0.0.1:23309/edumate_w3_api`. Hai lỗi lượt đầu nằm ở fixture ADMIN và phép so sánh của harness, cả hai đạt sau khi sửa harness. |
| T08 | **NOT RUN**, chờ W4 và mốc có lịch thật. |

Lệnh browser từ gốc repo. Đặt `QA_DIR` tới `%TEMP%\edumate-w3-browser-qa` và `NODE_PATH` tới `%TEMP%\edumate-w2-isolated\pw\node_modules`. Chạy `node "$env:QA_DIR/browser-retest.cjs"`, `node "$env:QA_DIR/late-retest.cjs"` và `node "$env:QA_DIR/mock.cjs"`. Bằng chứng trong `browser-retest.log`, `results-retest.json`, `late-retest.log`, `mock-retest.log` và ảnh trước/sau trong thư mục QA. Lượt thiếu origin Vite trả 403 khi ghi. QA cấu hình đúng origin rồi chạy lại.

Lượt kiểm tra JAR sau refactor dùng lại các lệnh browser và lưu `browser-final.log`, `results-final.json`, `db-final.txt`, `late-final.log`, `results-late-final.json` và `mock-final.log`. Run đổi tài khoản `668701f9` xác nhận B không thấy môn của A. Browser không phát sự kiện nhận response cũ sau đổi tài khoản, nên lớp browser chưa chứng minh được phản hồi cũ đến UI. Vitest kiểm trực tiếp logic loại phản hồi đó.

QA khởi động bản sao JAR cuối bằng `java -jar "$env:TEMP/edumate-w3-api-qa/qa-final.jar"` và chạy `node "$env:TEMP/edumate-w3-api-qa/api-qa.cjs"`. Sau khi khởi động lại cùng JAR trên cùng schema, chạy `node "$env:TEMP/edumate-w3-api-qa/restart-replay.cjs"`. `api-results.json` lưu từng assertion HTTP và snapshot MySQL đã loại thông tin đăng nhập. `qa-report.md` trong cùng thư mục lưu các bước thiết lập và sự phân biệt giữa rollback JUnit với QA HTTP.

Backend ghi JUnit XML trong `BE/EduMate/EduMate/build/test-results/test` và các báo cáo trong `BE/EduMate/EduMate/build/reports`. T01 có 3 unit test về trim, độ dài, màu, null và trường vắng mặt. Suite tích hợp W3 dùng repository spy để buộc lỗi khi ghi receipt, rồi xác nhận cả môn và phiên bản không đổi.

Lượt nâng V4 mô phỏng của agent dev **PASS**. Sau khi tạo fixture W2, agent gỡ bảng course và mục Flyway V5 trên đúng schema suite cô lập, rồi chạy `.\gradlew.bat --no-daemon test --tests com.uit.se.doan2.edumate.CourseApiIntegrationTest`. Cả 3 test đạt sau khi V5 được áp lại. Hồ sơ 161 và busy block 21 cùng owner vẫn tồn tại. Số busy block giữ ở 5. Đây là lượt mô phỏng V4 từ schema test đã có V5.

QA nâng V4 nguyên bản **PASS** trên schema riêng `127.0.0.1:23309/edumate_w3_legacy`. QA khởi động JAR với `--spring.flyway.target=4 --spring.jpa.hibernate.ddl-auto=none` và chạy `node "$env:TEMP/edumate-w3-api-qa/legacy-seed.cjs"` để tạo hồ sơ W1 và lịch bận W2 qua API. Sau khi khởi động cùng JAR với cấu hình Flyway mặc định, `node "$env:TEMP/edumate-w3-api-qa/legacy-verify.cjs"` xác nhận history tăng từ 4 lên 5, một hồ sơ và một busy block giữ nguyên, `input_version=1`, danh sách course rỗng và ba API trả 200. Xem `legacy-v4.log`, `legacy-v5.log` và `legacy-upgrade.json` trong `%TEMP%\edumate-w3-api-qa`.

Điều phối viên đối chiếu schema `127.0.0.1:23307/edumate_test` bằng MySQL CLI. `SELECT version,success FROM flyway_schema_history ORDER BY installed_rank` trả V1–V5 thành công. `SHOW INDEX FROM course` xác nhận unique `(owner_id,id)` và index `(owner_id,archived_at,name,id)`. Truy vấn `information_schema.KEY_COLUMN_USAGE` cho bảng `course` xác nhận `owner_id → student_profile.user_id`. Rà source backend W3 bằng `rg` tìm SQL, JDBC và ORM truy vấn trực tiếp. Chỉ câu SQL ở `CourseArchiveImpactRepository` khớp với lần rà này.

### Đối chiếu T01–T08

| ID | Kết quả | Bằng chứng và giới hạn |
|---|---|---|
| T01 | PASS | 3 unit test của validator và ma trận HTTP kiểm biên, khoảng trắng, màu, null, trường tùy chọn và trường lạ. |
| T02 | PASS | V1–V5 trên schema trống, nâng V4 nguyên bản có hồ sơ và lịch bận, kiểm chứng khóa ghép và vị trí truy vấn ở repository. |
| T03 | PASS | 6 API, giới hạn phân trang, tên trùng, mã dùng ở hai owner, trường tùy chọn, lọc archive và chặn sửa môn đã lưu trữ. |
| T04 | PASS | 401, 403 cho ADMIN-only, 404 thiếu hồ sơ, truy cập chéo và replay với key/fingerprint của A. Đối chiếu tổng danh sách và DB của từng owner. |
| T05 | PASS | If-Match thiếu, sai, cũ, replay cùng phiên và sau restart, payload khác dùng lại key cũ và cạnh tranh W3 với W1. JUnit gây lỗi ghi receipt để kiểm rollback. |
| T06 | PASS | Preview chỉ đọc, hủy trong browser, xác nhận thiếu/sai/cũ, archive, lịch sử, receipt và replay. |
| T07 | PASS | 128 Vitest và browser 9/9 trên JAR sau refactor. Cách ly tài khoản qua browser và bỏ phản hồi cũ qua Vitest. Browser chưa quan sát được sự kiện nhận phản hồi cũ sau điều hướng. Hồi quy dữ liệu mẫu có test riêng. |
| T08 | NOT RUN | Chờ task và phiên lịch thật. |
