# W3 — Test Plan và Test Report

[Chỉ mục kết quả](../W3-courses.md) · [Kế hoạch T01–T08](../../dev-plan/W3-courses/test-plan-report.md) · [AC](acceptance-criteria.md)

## Test Plan

Phạm vi và kết quả mong đợi nằm trong [kế hoạch kiểm thử](../../dev-plan/W3-courses/test-plan-report.md#test-plan). QA dùng dữ liệu giả lập và schema tách với suite có cleanup.

## Test Report

### Hai finding P1 — kiểm tra ngày 2026-12-15

**Phạm vi và phiên bản:** nhánh `w3`, HEAD `619eb95` (Availability redesign), commit Courses ngay trước là `3629a6f`; kiểm tra trên working tree có sửa P1, chưa commit. Các kết quả lịch sử bên dưới không phải kết quả chạy lại trên working tree này. CI GitHub Actions trên commit cuối **NOT RUN / chưa xác minh**; không suy ra CI xanh từ kiểm thử local. AC09/T08 vẫn chờ W4.

| Kiểm tra | Kết quả và bằng chứng |
|---|---|
| FE hồi quy trước sửa | **FAIL như kỳ vọng** `npm.cmd test -- --run src/views/CoursesView.spec.ts` tại `FE`: 1/4 ca lỗi, mong mã `NEW` nhưng nhận `OLD`. |
| FE hồi quy sau sửa | **PASS** `npm.cmd test -- --run src/views/CoursesView.spec.ts src/stores/coursesStore.spec.ts`: 17/17 ca; `npm.cmd run type-check` cũng PASS. |
| FE cài đặt tại checkout | **FAIL** `npm.cmd ci` tại `FE`: Windows EPERM khi xóa `node_modules/@esbuild/win32-x64/esbuild.exe`, tiến trình esbuild đang sử dụng file. Không dừng tiến trình có sẵn. |
| FE bản sao working tree | **PASS** `npm.cmd ci`, `npm.cmd run type-check`, `npm.cmd run build` tại bản sao `.w3-p1-fe-verification`; SHA-256 của toàn bộ file FE được Git theo dõi khớp working tree. `npm ci` báo 8 moderate và 2 critical trong audit. Bản sao đã được xóa sau kiểm tra. |
| FE test mặc định | **FAIL** `npm.cmd test` trên bản sao: lần đầu 148/151 PASS, ba ca điều hướng timeout 5 giây khi chạy đồng thời type-check và build; chạy lại riêng 150/151 PASS, ca redirect trong `authStore.spec.ts` vẫn timeout. |
| FE test giới hạn worker | **PASS** `npm.cmd test -- --maxWorkers=2` trên cùng bản sao: 151/151 ca, 25 file. Đây là kết quả với tham số khác, không thay thế kết quả thất bại của lệnh mặc định. |
| Backend test đích | **PASS** `.\gradlew.bat --no-daemon test --tests com.uit.se.doan2.edumate.CourseApiIntegrationTest --tests com.uit.se.doan2.edumate.IsolatedTestDatasourceTest`, 6 ca trên MySQL cô lập. Kiểm tra ghi đè datasource production trước bản bổ sung cuối bị chặn khi khởi tạo context; test initializer sau đó kiểm các override Flyway và Hikari. Unit kiểm URL cổng 3306; chưa chạy MySQL thực ở cổng 3306. |
| Backend full gate tại checkout | **FAIL** `.\gradlew.bat --no-daemon clean check bootJar`: `:clean` không xóa được `build/libs/EduMate-0.0.1-SNAPSHOT.jar` đang được giữ bởi tiến trình khác. Không dừng tiến trình đó. |
| Backend bản sao, các lượt đầu | **FAIL** cùng lệnh tại `.w3-p1-be-verification`: lượt đầu có 2 lỗi thứ tự import `checkstyleTest`; sau khi sửa, lượt tiếp theo có 1 lỗi `pmdTest` CloseResource. Đã sửa và kiểm tra lại các task tương ứng. |
| Backend full gate bản sao sau sửa | **PASS** `.\gradlew.bat --no-daemon clean check bootJar`, exit 0, 13 task. JUnit **PASS** 119 ca, 0 lỗi, 0 bỏ qua; Checkstyle main/test **PASS**; PMD main/test **PASS**; `jacocoTestReport` **PASS**; `bootJar` **PASS**. SHA-256 của toàn bộ 82 file dưới `src`, gồm test chưa tracked, khớp working tree. JaCoCo ở đây là task tạo báo cáo, không khẳng định có ngưỡng coverage riêng. |

Môi trường: Windows, Java 21, Node 22.22.2; MySQL 8.0.45 riêng tại `127.0.0.1:23307/edumate_test`, tài khoản chỉ có quyền schema test, mật khẩu lấy từ môi trường. Các kết quả backend sau bản sửa cuối được ghi riêng bên dưới.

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

## Báo cáo finding Archive Impact — 11 mục

### 1. Tóm tắt

Source đã bỏ cách quyết định tác động bằng metadata bảng và thay bằng provider `TASK`/`SESSION` có vòng đời cấu hình tường minh. Kiểm thử đích PASS 12/12 và quality gate toàn bộ trên bản sao PASS 126/126; 92 file có mã băm trùng khớp trước/sau. Lệnh `clean` tại checkout FAIL vì JAR bị tiến trình khác khóa; bản sao đã được kiểm tra độ tương đương bằng hash. Provider trong test là test double; tích hợp Task/Session thật, AC09 và T08 vẫn NOT RUN.

### 2. Nguyên nhân gốc

`SchemaCheckedCourseArchiveImpactReader` trả danh sách rỗng khi metadata không thấy bảng và 503 khi có bảng. Metadata chỉ cho biết schema, không xác định record, owner, hay đầy đủ impact; sau migration W4, cả course không có dependency cũng có thể bị 503.

### 3. Giải pháp và lý do kiến trúc

`CourseArchiveImpactReader` tổng hợp `CourseArchiveDependencyProvider` theo module. `NOT_IMPLEMENTED` biểu thị module chưa được phát hành; `INTEGRATED` đòi đúng một provider và lần đọc đầy đủ thành công. Danh sách rỗng chỉ hợp lệ sau lần đọc thành công. Ngoại lệ, kết quả null/không hợp lệ, cấu hình/provider thiếu, trùng, thừa hoặc trạng thái sai đều fail closed với 503 `ARCHIVE_IMPACT_UNAVAILABLE`. Cổng này giữ CourseService, khóa owner, fingerprint và transaction hiện hữu, đồng thời tránh để Course truy cập repository của module khác. Provider chỉ đọc, không tự thực thi cascade.

### 4. Phương án đã cân nhắc

| Phương án | Hệ quả |
|---|---|
| Kiểm metadata bảng | Không xác định được record/owner/impact; schema mới có thể chặn diện rộng. Finding gốc loại phương án này. |
| Luôn trả danh sách rỗng | Có thể âm thầm archive khi có dependency thật, phá vỡ fail-safe. |
| Course đọc trực tiếp repository Task/Session | Ghép chặt module, vượt ranh giới kiến trúc và buộc triển khai module tương lai trong W3. |
| Provider theo module và lifecycle tường minh | Chọn làm hợp đồng tích hợp; danh sách rỗng chỉ từ lần đọc thành công, còn trạng thái unavailable thì fail closed. Tách contract khỏi chính sách xử lý task/session. |

### 5. Files đã đổi

Trong working tree implementation đã xóa `SchemaCheckedCourseArchiveImpactReader.java` và `CourseArchiveImpactRepository.java`; thêm `CourseArchiveDependencyProvider.java`, `ProviderCourseArchiveImpactReader.java`; sửa `application.yml` và `CourseApiIntegrationTest.java`; thêm `ProviderCourseArchiveImpactReaderTest.java` và `CourseProviderIntegrationTest.java`. Các đường dẫn và mục đích được liệt kê ở [Evidence](evidence.md#finding-archive-impact). Báo cáo này không gồm các thay đổi approved docs có trước và không liên quan.

### 6. Luồng Archive Impact

Preview kiểm tra owner/course, sau đó đọc provider trong transaction của request và tạo fingerprint theo impact. Confirm kiểm receipt/idempotency và các precondition, đọc lại impact, so fingerprint/trạng thái blocked, rồi archive và ghi version/receipt nguyên tử. Replay trả kết quả cũ. Provider lỗi hoặc kết quả không xác định trả 503; impact stale, thay đổi hoặc bị chặn thì không archive. Khi có session thật, workflow phải tạo và apply revision được sinh viên xác nhận trước khi bật provider theo D-09.

### 7. Contract tích hợp module tương lai

Provider nhận `(ownerId, courseId)`, trả `Dependencies`, dùng repository có điều kiện owner và tham gia transaction của lệnh gọi. Mọi mutation dependency phải khóa StudentProfile cùng owner trước khi sửa, tăng `inputVersion` trong cùng transaction, và khi gán course phải kiểm tra course còn hoạt động, thuộc cùng owner. Provider tính lại impact theo thời điểm ở mỗi lần đọc, đồng thời báo `blocked` nếu workflow thực chưa thể xử lý an toàn. D-09 chi tiết được owner duyệt ngày 2026-12-15: [quy tắc archive, atomicity, completion rate và các cổng W4–W9](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md).

### 8. Kết quả regression tests

**PASS 12/12 targeted** theo `BE/EduMate/EduMate/build/qa-archive-impact-evidence/targeted.log`, checkout có commit nền `w3@68da9fe` và working-tree source hiện tại: `CourseApiIntegrationTest` 5, `IsolatedTestDatasourceTest` 3, `ProviderCourseArchiveImpactReaderTest` 4; 0 fail/error/skip. Lệnh: `./gradlew.bat --no-daemon test --tests '*ProviderCourseArchiveImpactReaderTest' --tests '*CourseApiIntegrationTest' --tests '*IsolatedTestDatasourceTest'`. MySQL 8.0.45 riêng loopback `127.0.0.1:23317/edumate_test`; credential lấy từ local environment.

Provider Spring integration test dùng `TestTaskProvider` double và không phải Task module thật. Checkout XML bị lượt `clean` xóa một phần; targeted counts ở trên được chốt từ test XML trước clean và build log.

#### Ma trận finding AI-T01–AI-T10

Các mã AI-T01–AI-T10 là ma trận riêng của finding theo yêu cầu gốc; không thay thế hay đổi trạng thái T01–T08 W3 ở phần trên.

| ID | Trạng thái | Bằng chứng và giới hạn |
|---|---|---|
| AI-T01 · Course không dependency | **PASS** | Preview/archive thành công trong cấu hình W3 hiện tại không tích hợp module. |
| AI-T02 · Provider giả trả impact | **PASS** | `CourseProviderIntegrationTest` dùng `TestTaskProvider` để trả danh sách giả và kiểm preview. |
| AI-T03 · Owner isolation | **PASS contract / NOT RUN real cross-module** | Contract truyền owner/course và test API với provider giả; chưa có Task/Session entity/provider thật để chứng minh cách ly owner liên module. |
| AI-T04 · Impact đổi sau preview | **PASS contract / NOT RUN real race** | Test double đổi impact để từ chối fingerprint cũ; chưa kiểm mutation lock/version và cạnh tranh DB với provider thật. |
| AI-T05 · Provider lỗi | **PASS** | Lỗi provider trả `ARCHIVE_IMPACT_UNAVAILABLE`; kiểm không có archive khi impact unavailable. |
| AI-T06 · Replay lệnh archive | **PASS** | MySQL API test xác nhận replay trả receipt cũ, không gọi lại impact reader và không tăng thêm version/receipt. |
| AI-T07 · Integrated provider trả rỗng | **PASS với test double** | Cấu hình integrated và provider giả trả empty vẫn cho archive. Không chứng minh module thật. |
| AI-T08 · Module chưa implement | **PASS ở contract W3** | `NOT_IMPLEMENTED` không cần provider; không phải bằng chứng hoàn thành AC09/T08. |
| AI-T09 · Cấu hình/kết quả sai | **PASS** | Contract test kiểm trạng thái sai, provider thiếu/trùng, lỗi provider và dữ liệu null/không hợp lệ đều fail closed 503. |
| AI-T10 · Rollback khi archive lỗi | **PASS** | MySQL API test làm impact reader lỗi ở lần đọc trong confirm và xác nhận course/version/receipt rollback. Reader là double; không thử rollback entity Task/Session thật. |

**Chưa chạy riêng:** provider trả `blocked=true` trong khi fingerprint vẫn hợp lệ và không thay đổi. Ca hiện có cùng lúc đổi `blocked` và impact, nên không cô lập được hành vi từ chối chỉ do `blocked`.

### 9. Full backend quality gate

Tại checkout, `./gradlew.bat --no-daemon clean check bootJar` **FAIL** ở `:clean` do `build/libs/EduMate-0.0.1-SNAPSHOT.jar` bị process khác khóa; không dừng process. Log `BE/EduMate/EduMate/build/qa-archive-impact-evidence/full-gate.log`. Trên bản sao kiểm chứng source, cùng lệnh **PASS**: 126 tests, 0 fail/error/skip; 13 task, Checkstyle main/test, PMD main/test, JaCoCo và bootJar PASS. Log `copy-final-gate.log`, XML `test-results/`, reports `reports/` trong thư mục evidence này. 92 file source/test/resource/wrapper/config có SHA-256 khớp trước và sau (`manifest-final-before.sha256`, `manifest-final-after.sha256`). Test cases gồm CourseProviderIntegrationTest 1, CourseApiIntegrationTest 5, ProviderCourseArchiveImpactReaderTest 4, IsolatedTestDatasourceTest 3. Bản sao dùng MySQL 8.0.45 riêng tại `127.0.0.1:23317/edumate_test`; database đã shutdown, datadir và password đã xóa sau khi chạy. Các compile BOM và Checkstyle/PMD failures ban đầu đã được sửa; lịch sử failure vẫn được giữ trong log.

### 10. Giới hạn và gate bắt buộc còn lại

Không có Task/Session provider production thật hoặc real linked entity tests. Transaction/owner isolation/race guarantee của module tương lai chưa được chứng minh bằng double. MySQL tests kiểm transaction rollback Course/version/receipt qua mocked impact reader; không chứng minh archive task/session và revision apply thực. Full gate 126 test trên bản sao PASS với 92 hash match; local checkout gate vẫn fail ở `:clean` do file lock. AC09/T08 **NOT RUN** cho real integration, dù D-09 đã approved. Bắt buộc W4 task entities, W5 real session/history, W6 atomic archive+revision Apply, W8 completion summary semantics, W9 replan stability theo decision detail.

### 11. Kết luận

**RESOLVED — phạm vi finding W3.** Kiểm tra schema đã được thay bằng lifecycle provider tường minh; kiểm thử contract/rollback đạt; backend quality gate đầy đủ PASS trên bản sao tương ứng, với 92 file hash trùng khớp. `clean` tại checkout bị chặn do khóa file và đã được ghi rõ. AC09/T08 **PENDING / NOT RUN** cho đến khi có bằng chứng tích hợp Task/Session thật theo các milestone; D-09 được duyệt không có nghĩa runtime đã triển khai policy.
