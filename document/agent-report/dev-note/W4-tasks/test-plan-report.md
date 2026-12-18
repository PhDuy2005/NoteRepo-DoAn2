# Test Plan / Test Report

## Popup xác nhận hoàn thành bị che

**Trạng thái** — Đã sửa và kiểm tra với HTTP mô phỏng; backend thật chưa kiểm tra.

### Test Plan

1. Mở popup chi tiết của một công việc chưa hoàn thành, ví dụ **Chuẩn bị demo lần 1**.
2. Nhấn **Hoàn thành** trong popup chi tiết.
3. Kiểm tra popup chi tiết tự đóng và hộp thoại **Hoàn thành công việc?** hiển thị ngay, sẵn sàng để chọn **Hủy** hoặc **Hoàn thành**.

### Test Report

- **PASS** — `beginComplete` đóng chi tiết trước khi mở xác nhận. Từ `FE`, `npm.cmd test -- src/views/TasksApiView.spec.ts`: 12/12 PASS; hủy gửi 0 POST, xác nhận gửi 1 POST đến đúng endpoint.
- **PASS (browser, HTTP mô phỏng)** — Chrome headless với Vite riêng: từ `FE`, `npm.cmd run dev -- --host 127.0.0.1 --port 15984 --strictPort`; từ gốc repo, `node FE/.w4-popup-check.cjs`. Harness tạm đã được xóa.
- **PASS (keyboard, browser với HTTP fixture)** — Chrome headless, Vite 15984; từ gốc repo `node FE/.w4-focus-check.cjs` (harness tạm đã xóa). Enter trên Hoàn thành chuyển focus vào xác nhận; Tab lần lượt qua Đóng hộp thoại → Hủy → Hoàn thành → Đóng hộp thoại; Escape đóng hộp thoại.
- **PASS (FE tổng hợp)** — từ `FE`, `npm.cmd test -- --maxWorkers=2`: 219/219 trên 32 file; `npm.cmd run type-check` và `npm.cmd run build` PASS.
- **NOT RUN** — Lưu trạng thái qua backend thật và W4 live suite: test MySQL không khả dụng từ process; Docker pipe bị từ chối quyền. Full backend gate cho lượt sửa hiện tại cũng NOT RUN.
- **FAIL theo báo cáo của owner** — Popup chi tiết vẫn mở sau bước 2. Hộp thoại **Hoàn thành công việc?** chỉ xuất hiện sau khi owner đóng popup chi tiết thủ công. Ảnh owner gửi trong cuộc trò chuyện hiển thị hộp thoại xác nhận lúc đó và tên công việc **Chuẩn bị demo lần 1**.
- **PASS (đối chiếu mã nguồn trước sửa)** — `rg -n -C 2 'viewing|completing' FE/src/views/TasksApiView.vue` cho thấy sự kiện `@complete` chỉ cập nhật `completing`. Popup chi tiết mở theo `store.detail`, còn hộp thoại xác nhận mở theo `completing`. Hai điều kiện có thể cùng đúng. Xem [TasksApiView.vue](../../../../FE/src/views/TasksApiView.vue#L430).
- **NOT RUN tại checkpoint trước sửa** — Chưa tái hiện độc lập trên trình duyệt. Kết quả browser sau sửa được ghi ở trên; lưu trạng thái backend thật vẫn chưa xác minh.

## Follow-up source changes after the recorded final gate

The FE changes made after the original final gate include the task form drawer/detail popup, the single date-time picker flow, per-field conflict resolution, and separate active/all course catalogs. `TaskController` also received explicit MVC parameter names. These changes are not covered by the historical FE 183-test/type-check/build or browser evidence below.

| Check | Result | Evidence |
|---|---|---|
| `git diff --check` | PASS | Ran after the follow-up edits; no whitespace errors. |
| `npm.cmd test -- --maxWorkers=2` (cwd `FE`) | PASS | 219/219, 32 files. |
| `npm.cmd run type-check` (cwd `FE`) | PASS | Follow-up source. |
| `npm.cmd run build` (cwd `FE`) | PASS | Follow-up source. |
| `node --test scripts/w4-tasks-live.test.cjs` (cwd `FE`) | NOT RUN | Not run for these follow-up edits. |

The focused simulated browser checks are recorded above; the live browser suite and actual backend persistence remain unverified for this updated source.

## Kết luận hiện hành — local verification complete

Original final backend gate **PASS** với terminal BUILD SUCCESSFUL;142 total/0 failures/0 errors/1 skipped upgrade. Dedicated V5→V6 upgrade có availability **PASS** riêng trên MySQL8.0.45. FE183/183/type/build/token PASS. Original final browser **PASS3/3**, run `f1c8e9a3`; source matched the gate at that time (manifest37 files được root rehash đối chiếu PASS). Follow-up source changes and their current verification state are recorded above. T07 chưa chạy **DEFERRED BY OWNER / NOT RUN**, CI/MySQL8.4 NOT RUN. Các resume/pause/failure entries phía dưới là lịch sử, không phải trạng thái mới nhất.

Final real browser command: `node --test scripts/w4-tasks-live.test.cjs`, cwd `FE`, environment `NODE_PATH` tới Playwright npm-cache đã có; `W2_TEST_CHROME=C:/Program Files/Google/Chrome/Application/chrome.exe`; `W4_TEST_API=http://127.0.0.1:18084/api/v1`; `W4_TEST_UI=http://127.0.0.1:15174`; fixture password sinh tạm qua environment, không lưu vào báo cáo. Vite `VITE_STUDYFLOW_MODE=api`, `VITE_API_BASE_URL=/api/v1`, `npm.cmd run dev -- --host 127.0.0.1 --port 15174 --strictPort`.

Artifacts tại `C:/Users/Admin/AppData/Local/Temp/w4-live-f1c8e9a3`: report.json, stdout.log, runtime-metadata.json và4 PNG. Root đọc report/log/runtime:3 scenarios PASS,1 Node test PASS/0 fail, total42.27s; Chrome158.0.8127.108; actual JDBC/catalog edumate_w4_browser/Flyway6; JAR SHA256 `6FEAC3643F54CFC486B7ABEDE3573EEDE210D5A3B5181793F69E477EB409CED7` khớp final gate. HTTP55×200,3×201,1×409 kỳ vọng,0×401. Verified create/reload/two-tab409/reassign/complete; direct archive/course cancel/mixed cascade/history; response A được thực sự delivery sau khi B đăng nhập.

Lượt trước `d5f45601`: **FAIL scenario1;2 NOT RUN** do worker khởi Vite API base tuyệt đối, route fulfill không forward đủ CORS header. Giữ artifact report.json. Đổi harness về relative `/api/v1`, không sửa application source, rerun final PASS. Astra review-only xác nhận AC08/09 trong phạm vi evidence; profile prerequisite/uncertain retry/double submit dựa Vitest, keyboard/6 widths dựa mock browser, không giả thành đã chạy riêng trên live.

Sau thu evidence, worker dừng đúng test API PID4468 và Vite PID25252, giữ app cũ PID45288/cổng8080. Không có source fix sau final gate; không commit/push.

## Final backend gate — PASS

`gradlew.bat --no-daemon --init-script %TEMP%/w4-build-dir.gradle clean check bootJar`, cwd `BE/EduMate/EduMate`, init đặt build directory `build-w4-verify`: terminal **BUILD SUCCESSFUL in 2m10s**,13 tasks executed, trên isolated `edumate_test`/MySQL8.0.45. Root đã đối chiếu XML **142 total,0 failures,0 errors,1 skipped**; Checkstyle main/test và PMD main/test đều0 findings. Skip là dedicated upgrade opt-in, đã PASS riêng có availability (không gọi skipped là PASS trong full suite). Log terminal được worker nhận từng chunk, không có full stdout file; report máy còn ở build directory.

Final JAR `BE/EduMate/EduMate/build-w4-verify/libs/EduMate-0.0.1-SNAPSHOT.jar`, SHA256 `6FEAC3643F54CFC486B7ABEDE3573EEDE210D5A3B5181793F69E477EB409CED7`, root hash độc lập khớp. [Source SHA manifest](source-sha256.txt) ghi37 changed/untracked source files, không chứa secret/build output. Source BE đã đóng băng; final browser đang đối chiếu JAR này. Các FAIL/PAUSED checkpoints bên dưới giữ lịch sử và không thay kết quả gate mới.

**Resume Phase C:** sau khi goal ACTIVE, Terra đã thu terminal session70527: **BUILD FAILED tại pmdTest,19 violations** (duplicate literals/ExecutorService CloseResource). Không dùng report trước đó0violation thay kết quả terminal này. Đang sửa test trong scope và chạy lại full gate; T07 bổ sung vẫn DEFERRED BY OWNER / NOT RUN.

## W4-SK01 — tạo skill được duyệt

- Artifact: [.agents/skills/edumate-java-quality/SKILL.md](../../../../.agents/skills/edumate-java-quality/SKILL.md), do subagent độc lập tạo bằng skill-creator; root review. Không có helper script nên helper runtime smoke test **N/A**.
- PowerShell kiểm frontmatter đơn giản, name/description bounds, không còn scaffold, mọi relative resource link: **PASS**. `git diff --check -- .agents/skills/edumate-java-quality` exit0, chỉ kiểm tracked diff; artifact mới còn untracked nên không dùng lệnh này thay validation nội dung.
- `py -3 C:/Users/Admin/.codex/skills/.system/skill-creator/scripts/quick_validate.py .agents/skills/edumate-java-quality`: attempted nhưng interpreter WindowsApps không truy cập được; validator thực sự **NOT RUN**. Không gọi structural check thay thế là kết quả quick_validate.
- Không chạy formatter/build/test lên source W4 để kiểm skill vì implementation/test vẫn PAUSED. Skill hướng dẫn kiểm hash formatter, dùng explicit argument arrays, import section đúng config, compile/lint và báo cáo; không tự sửa PMD nghiệp vụ.

**Cập nhật W4-QA01 2026-12-15:** owner cho phép tạm thời chưa test T07. Các ca T07 chưa viết/chưa chạy chuyển thành **DEFERRED BY OWNER / NOT RUN**; các kết quả race/replay đã chạy vẫn giữ bằng chứng cũ. Không cần chạy phần hoãn trong đợt hiện tại; không gọi phần hoãn là PASS. Checkpoint lịch sử bên dưới không hủy quyết định mới này.

**CHECKPOINT PAUSED 2026-12-15:** FE183/183 và live3/3 PASS trên JAR trước refactor/Clock cuối. Backend142 total/0fail/1upgrade skip; dedicated upgrade có availability PASS riêng. Report Checkstyle/PMD cuối0violation, nhưng **terminal exit code full gate cuối chưa thu**, không ghi BUILD SUCCESSFUL. T07 create/edit/complete/direct archive vs Course confirm chưa viết/chưa chạy. CI/MySQL8.4 và browser final JAR chưa kiểm chứng. Các mục sau giữ lịch sử theo thời điểm, không thay checkpoint này.

[Index](../W4-tasks.md)

## Test Plan

Theo [T01–T10 và G-D09 trong plan](../../dev-plan/W4-tasks/test-plan-report.md). Không thu hẹp phạm vi theo baseline hiện có.

## Test Report

| Kiểm tra | Lệnh / môi trường | Kết quả |
|---|---|---|
| Baseline FE trước tích hợp W4 | `npm.cmd test -- --maxWorkers=2`, cwd `D:/CodeLearning/NoteRepo/FE`, main@9aa6800 với implementation đang viết song song; Vitest bắt đầu 19:34:55, duration 40.12s | **PASS**, exit 0, 26 files / 159 tests. Đây là baseline, chưa bao gồm kiểm chứng đầy đủ code W4; cần chạy lại sau tích hợp. |
| T01–T10 W4 hoàn chỉnh | Chưa thực thi đầy đủ | **NOT RUN**, đang triển khai |
| G-D09 Session/revision/summary | Ngoài W4, phụ thuộc W5/W6/W8/W9 | **NOT RUN** |

Không có kết quả CI hay browser W4 ở thời điểm ghi nhận này.

### Lượt triển khai ban đầu — chưa phải final gate

- Theo báo cáo Terra: `gradlew.bat test --tests '*AcademicTaskTest'` **PASS**, 2 domain tests; chưa đủ coverage T01–T07. `compileJava` **PASS**. Kết quả máy sẽ được đối chiếu khi có suite đầy đủ.
- `gradlew.bat clean check bootJar` **FAIL tại clean**, file JAR bị tiến trình EduMate PID 45288 giữ (PID được xác minh read-only); chưa chạy tới check. Không dừng app đó.
- `gradlew.bat check` **FAIL checkstyleMain** trên Task code mới; Terra đang sửa và viết integration tests. Chưa coi quality gate đạt.
- Theo báo cáo Astra: browser **mô phỏng API** final 1/1 PASS, artifact `C:/Users/Admin/AppData/Local/Temp/w4-1797338487709`. Trước đó có lượt **FAIL ERR_CONNECTION_REFUSED** vì Vite đã dừng; restart Vite rồi chạy lại. Không dùng kết quả này thay T09 real E2E.
- FE regression ban đầu **FAIL 182/183 và 1 error**, test app shell cũ vẫn kỳ vọng `/tasks` bị gated; Astra sửa test để dùng Pinia và kiểm `/dashboard` vẫn gated. Đang chờ full rerun, không ghi PASS cuối.

DB blocker: cả hai bộ credential local `.env`/`.env.verification` bị MySQL native 3306 từ chối ở read-only SELECT; Docker engine pipe không tồn tại. Root đang khôi phục Docker engine để provision DB test cô lập, chưa đụng dữ liệu native.

Cập nhật môi trường: DB user ở trên bị từ chối, nhưng root credential local `.env` đã xác minh read-only thành công trên **MySQL 8.0.45**. Terra đang provision test/browser catalogs tách biệt; chưa có runtime PASS. Baseline MySQL 8.4 vẫn chưa được chứng minh.

Theo handoff Astra sau các bản sửa: FE full regression `npm.cmd test -- --maxWorkers=2` **PASS 183/183**, 28 files, 53.74s; `npm.cmd run type-check` **PASS**; `npm.cmd run build` **PASS**, 1094 modules; token check ba file TaskForm/TasksApiView/CoursesApiView **PASS**, 0 unresolved. `git diff --check -- FE` **PASS**, có cảnh báo LF/CRLF. `node --check FE/scripts/w4-tasks-live.test.cjs` **PASS** chỉ syntax; live browser vẫn **NOT RUN** trong lúc chờ API.

### Runtime MySQL 8.0.45 và API riêng

- Terra: `gradlew.bat test --tests '*TaskApiIntegrationTest'` **PASS 3 integration tests**, gồm owner isolation/replay/stale/cascade, validation/complete/direct archive replay và concurrent same-version commands (201+409). Guard kiểm declared URL, actual JDBC URL/catalog trước fixtures. Chưa dùng 3 test thay toàn bộ T01–T07.
- Terra: `gradlew.bat test --tests '*TaskMigrationIntegrationTest'` **PASS**, catalog `app_test` rỗng được xác minh trước chạy; Flyway tới V5, fixture user/profile/course, migrate V6, preserve data và composite FK từ chối cross-owner. Catalog hiện có dữ liệu, không tự cleanup. Sau đó test đổi sang opt-in `W4_UPGRADE_DB_URL`, cần catalog rỗng mới khi rerun.
- Root: `gradlew.bat --no-daemon --init-script <TEMP>/w4-bootjar.init.gradle bootJar` **PASS**, 27s, output riêng `build/w4-libs` để tránh JAR của app cũ đang khóa. Đây không phải full clean gate.
- Khởi động browser API lần đầu **FAIL** do root cấu hình JWT TTL PT2H vượt maximum 30 phút; sửa launcher về PT30M, PID5076 khởi động **PASS**, GET `http://127.0.0.1:18084/actuator/health` HTTP200. Log Flyway xác minh JDBC URL `jdbc:mysql://127.0.0.1:3306/edumate_w4_browser`, default catalog `edumate_w4_browser`, 6 migrations valid/schema V6. Database này tách khỏi test cleanup và app cũ.
- Docker Desktop restart **FAIL**, timeout dừng process8044; không dùng Docker cho kết quả MySQL8.0.45 ở trên. Compatibility8.4 vẫn chưa được chứng minh.

### Bổ sung kiểm chứng và review

Root đã đối chiếu XML `build/test-results/test/TEST-com.uit.se.doan2.edumate.TaskApiIntegrationTest.xml`: **PASS 5 tests, 0 failures/errors**, timestamp `2026-12-15T12:49:16.640Z`, 23.966s. Bao gồm rollback trên injected receipt failure và race reassign/archive, sau lượt 4 tests có 1 failure đã được sửa. Kết quả này chạy trước các chỉnh format tiếp theo; cần final rerun.

Root bổ sung `AcademicTaskBoundaryTest` cho credit fixture tổng hợp: in-progress tại deadline equality, overdue sau deadline, reject estimate edit sau credit, giữ credit khi reassignment, completion ưu tiên và archive giữ completed state; thêm domain effort/importance/identity bounds. Test **NOT RUN** tại thời điểm bổ sung; không thêm production credit API.

Root đã xem ảnh live `w4-live-24722767/course-impact.png` và `mobile.png`: preview mobile liệt kê completed giữ nguyên / unfinished cascade / already archived giữ lịch sử; task cards và controls wrap trong viewport. Đây là visual review hai ảnh, không thay cho measured responsive matrix hay final live rerun.

### FE final trên backend đóng gói trước final Java gate

Root đã đọc `report.json` và `stdout.log` của run **7d4a159d**, thư mục `C:/Users/Admin/AppData/Local/Temp/w4-live-7d4a159d`: **PASS 1 Node test, 3/3 scenarios**, 38.89s; Chrome158.0.8127.108, desktop1366×900/mobile375×812. Real API18084, UI15174, không mocked response. Gồm create/reload/two-tab409/reassign/complete; direct archive/course cancel/mixed cascade/history; phản hồi A thực sự delivery sau khi B đăng nhập. HTTP 55×200, 3×201, 1×409 kỳ vọng, không401. Báo cáo có ảnh stale/mobile/course-impact/second-account; không credential/token. Sau khi Java code thay đổi cần xác minh tương đương hoặc rerun trên jar cuối.

Sau sửa hai request401 dư từ watcher account transition: `npm.cmd test -- --maxWorkers=2` **PASS 183/183**, 28 files, 52.61s; type-check/build **PASS**, 1094 modules, token check0 unresolved. Mock visual run cuối `w4-1797339021848` **PASS** 4 states×6 widths. Astra đã dừng Vite kiểm thử. Không có kết quả CI.

### Full Java gate — vòng phát hiện regression

Lượt `clean check bootJar` qua init script đổi build directory sang `build-w4-verify`: clean/compile/bootJar/checkstyleMain đã PASS, nhưng tổng gate **FAIL** vì checkstyleTest và 43/139 test failures. XML được root đọc: BackendIntegrationTests42 failures do cleanup cũ chưa xóa academic_task trước course/users; CourseApiIntegrationTest1 failure do cơ chế inject lỗi cũ giả định đọc impact lần hai. Terra đã sửa cleanup theo FK, giữ guard và cập nhật inject failure qua command port; đang chạy lại. Không dùng fresh schema để né lỗi cleanup.

Root đối chiếu XML trong `build-w4-verify/test-results/test`: AcademicTaskBoundaryTest **PASS2**, TaskServiceClockTest **PASS3**, AcademicTaskTest **PASS2**, TaskApiIntegrationTest **PASS5**. TaskMigrationIntegrationTest **SKIPPED1** trong full run vì không cấp opt-in catalog upgrade rỗng; không đếm skip là PASS. Dedicated upgrade run trước đó có bằng chứng PASS riêng.

Independent EXPLAIN: [output MySQL run8f39e97902](explain-mysql-8f39e97902.txt), schema browser riêng, 2 synthetic owners×500 tasks. Hai query list có filesort, query owner/course chọn owner index trong fixture một course/owner. Đã khảo sát query plan theo T02; không có SLA hay kết luận thời gian thực thi, chưa đủ căn cứ đổi index. Fixture giữ lại và đánh dấu mô phỏng.

Lượt session70522: **142 tests total, 0 failures, 1 skipped** (upgrade opt-in), nhưng full gate vẫn **FAIL checkstyleTest** ở hai finding import/line-length; đã sửa sau lượt task đó, cần rerun để xác minh. clean/compile/bootJar/checkstyleMain/test PASS trong lượt này. TaskAccessIntegrationTest3 scenarios đã được chạy trong suite; không suy từ kết quả test sang toàn bộ quality gate.

Source architecture review của root: runtime JPQL `@Query` ở AcademicTaskRepository; Task/Course services không chứa SQL/JdbcTemplate/EntityManager/createQuery. Reader Task chỉ đọc, command port riêng gọi dưới Course transaction. Đây là source review, không thay cho rollback/race runtime tests.

## Checkpoint khi người dùng yêu cầu tạm dừng

- Dedicated upgrade session37147: `gradlew.bat test --tests '*TaskMigrationIntegrationTest'`, `W4_UPGRADE_DB_URL=jdbc:mysql://127.0.0.1:3306/app_test`, MySQL8.0.45: **PASS**, V5→V6 giữ user/profile/course/**busy_block availability**, composite FK chặn cross-owner. Chỉ reset catalog app_test do lượt W4 provision và xác minh chứa fixture mô phỏng; không reset app thật/browser schema.
- Final session70527: `gradlew.bat --init-script %TEMP%/w4-build-dir.gradle clean check bootJar`, init đặt build directory `build-w4-verify`. Agent báo còn chạy khi bị ngắt; **chưa nhận terminal exit code**. Root đọc XML tại20:02:24:142 total/0 failures/1 skipped; Checkstyle main/test và PMD main/test0 violations tại20:01–20:02. Đây là bằng chứng từng report, tổng gate **NOT VERIFIED**.
- Course cascade đã chuyển sang injected Clock sau70522; chưa browser rerun trên JAR chứa sửa đó. API kiểm thử root tạo dùng PID5076/port18084/schema edumate_w4_browser; chưa kiểm tra lại trạng thái tiến trình khi pause. App cũ PID45288 không bị dừng. Vite đã được Astra báo dừng sau live run.
- TaskAccessIntegrationTest hiện3 tests: authentication/profile/ADMIN; foreign course/PATCH; filter/pagination. Root đọc XML3 tests/0 failures. Agent viết file chưa tự nhận PASS khi chưa thấy runtime; report root là nguồn đối chiếu.
- T07 create/edit/complete/direct archive cạnh tranh Course confirm: **NOT IMPLEMENTED / NOT RUN**. Không suy hai race mẫu thành coverage mọi mutation.
- Không khởi chạy test/build mới sau lệnh pause. Khi tiếp tục phải kiểm tra source/process/report hiện hành, thu terminal result nếu còn hoặc chạy gate mới trên source đóng băng.
