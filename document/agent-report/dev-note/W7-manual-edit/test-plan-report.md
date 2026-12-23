# W7 · Test Plan / Report

[Chỉ mục](../W7-manual-edit.md)

## Test Plan

Xem ma trận và lệnh dự kiến trong [dev-plan W7](../../dev-plan/W7-manual-edit/test-plan-report.md#test-plan).

## Test Report

| Ca | Kết quả | Bằng chứng |
| --- | --- | --- |
| T1 · Active/Draft API | PASS | `node .tmp/w78-qa/w7-api.cjs`, log `.tmp/w78-qa/w7-api-retest.log`. `node .tmp/w78-qa/w7-version.cjs` kiểm Draft giữ inputVersion, Active tăng một lần và draft cũ trả `409 STALE_INPUT`, request `ecf5d264-f91f-420f-9d82-fa2a6aedc0a8`. |
| T2 · Biên validator | PASS | `node .tmp/w78-qa/w7-api.cjs`, `node .tmp/w78-qa/w7-boundaries.cjs`, `node .tmp/w78-qa/w7-reservation.cjs`. Log tương ứng `w7-api-final.log`, `w7-boundaries.log`, `w7-reservation.log`. Qua 30/180, từ chối 29/181, hạn nộp đúng biên/quá một phút, khoảng kề và chồng một phút, nghỉ 14/15, cap 240/241, phần giữ liên tuần 150+30/150+31, task đã xong và ngoài tuần. |
| T3 · Xác nhận, replay và Apply | FAIL lần đầu, PASS retest | `.tmp/w78-qa/w7-api-before-fix.json` ghi plan 8/revision 47 trả `409 PLAN_INVALID`. Sau sửa, `.tmp/w78-qa/w7-api-retest.log` ghi Apply revision 74 thành công. Request xác nhận `a86c2cb5-9a8f-4a38-ae01-04ad9123590b`, replay `5f267487-2921-4f37-8348-aed285bcbc0a`. MySQL 13677/`w78_browser` có một `SESSION_BUSY_OVERRIDE` cho revision 74, allocation 378. `node .tmp/w78-qa/w7-challenge-change.cjs` xác minh khi có thêm block trong lúc chờ xác nhận, fingerprint cũ trả 409 cùng hai xung đột và không đổi pointer. Sau xác nhận fingerprint mới, revision 170 được áp dụng. Log `.tmp/w78-qa/w7-challenge-change.log`, request cũ `3bc712a2-dd72-4d8c-9197-62e1c1fe972a` và lần chấp nhận `200942ec-6a13-43fa-84c5-281824394119`. |
| T4 · Hai lệnh cạnh tranh và rollback | PASS | Harness HTTP có một lệnh thắng ở cùng base. `node .tmp/w78-qa/w7-rollback.cjs` dùng trigger giới hạn owner và key tại insert receipt trên 13677/`w78_browser`. Request `3d9e5d74-fa2e-4e88-b1b4-53ef404e9f1b` rollback cả audit, revision, pointer, inputVersion và receipt. Retry `02bb2214-b60e-4033-a151-2906a55ac189` ghi đúng một lần. Log `.tmp/w78-qa/w7-rollback.log`. |
| T4 · W7-01 | PASS | `PlanningCommandIntegrationTest` trên MySQL 13679/`edumate_test`, 12 test, 0 skipped. Clock cố định kiểm mốc endAt cho phép sửa Active hiện tại và giữ allocation gốc, cùng remaining 120 phút. Mốc startAt chặn xóa, ghim chặn dời/xóa, bỏ ghim riêng cho phép tiếp tục. |
| TX · W7-01 và snapshot D-09 | PASS | `node .tmp/w78-qa/w7-retrospective.cjs`, log `.tmp/w78-qa/w7-retrospective.log`. Trên MySQL 13677/`w78_browser`, sửa phiên đã kết thúc từ revision 190 sang 191 thành công. Projection không cho check-in ở allocation đã sửa và lệnh trực tiếp trên revision mới trả `409 PROTECTED_SESSION`. Tổng phút, tỷ lệ, mẫu số và ledger version vẫn giữ nguyên. Request sửa `9261eaf7-51d4-4254-81f3-393522e6a958`, request check-in `cc693d73-c4a1-4c76-b329-6b6136363c56`. |
| T5 · Ghim, lịch sử và Generate | PASS | `node .tmp/w78-qa/w7-browser.cjs`, log `.tmp/w78-qa/w7-browser-final.log`, revision 101 sau lưu và revision 100 cũ giữ nguyên, request `263e3730-dd0d-499c-af8e-ad3bc7f78e7c`. Ảnh `.tmp/w78-qa/w7-edit-1366.png`, `.tmp/w78-qa/w7-edit-375.png`, `.tmp/w78-qa/w7-history.png`. API Generate giữ logical ID, giờ, ghim và audit origin 663 từ Active 129 sang Draft 130. Sau khi thêm giờ bận chồng lên ghim, run 27 FAILED và hai pointer giữ nguyên. Log `.tmp/w78-qa/w7-api-final.log`. |
| T5 · Bàn phím trên Draft, Apply, giữ form khi 409 | PASS | `node .tmp/w78-qa/w7-draft-browser.cjs`, log `.tmp/w78-qa/w7-draft-browser-retest.log`. Enter mở dialog, Escape trả focus, Space ghim, Enter lưu Draft 162→163. Active 161 được giữ tới lúc Apply. Retest `node .tmp/w78-qa/w7-draft-browser.cjs --stale`, log `.tmp/w78-qa/w7-draft-browser-stale.log`, request `ec031239-031e-47d0-8a03-b884e50c56f3` trả 409, form giữ ghim, tải lại phiên bản và lưu revision 174 với request `e67ebb82-0a40-4b08-81c4-2c3011798a5c`, Apply `f203e86d-4a2d-4902-a33e-4e31df180069`. Ảnh `.tmp/w78-qa/w7-draft-edit.png` 1366 × 900. Lượt trước sửa focus có FAIL trong `.tmp/w78-qa/w7-draft-browser.log`. Lượt stale đầu tiên giữ được form nhưng bước Apply hết thời gian chờ trong `.tmp/w78-qa/w7-draft-browser-stale-initial.log`. |
| TX · V2 → V10 → V13 | PASS | MySQL 8.4.13 tại 13679/`app_test`. Seed hai user ở V2, bổ sung lịch và audit cũ ở V10, kiểm dữ liệu và constraint sau nâng cấp. [XML](../../../../.tmp/w78-w7-dev/evidence/TEST-W7-v2-through-v10-latest.xml), 1 test chạy, 0 skip. Ca riêng của W8 kiểm chuỗi đến V14. [Báo cáo W8](../W8-progress/test-plan-report.md#kiểm-độc-lập-luồng-ghi) |
| TX · Precondition/cách ly owner | PASS ở phạm vi đã chạy | Cùng harness HTTP kiểm thiếu If-Match và request đổi owner. |
| TX · Cạnh tranh với check-in | PASS | `node .tmp/w78-qa/w78-races.cjs`, log `.tmp/w78-qa/w78-races.log`. MySQL 13677/`w78_browser` xác nhận hai transaction chờ khóa profile thực. Kiểm cả hai thứ tự cho check-in đối đầu Apply và sửa lịch Active. Check-in thắng ghi đúng một ledger/60 phút, Apply hoặc sửa lịch trả 409. Revision thắng làm check-in phiên bản cũ trả 409, ledger vẫn rỗng. |

### Lệnh và kết quả developer

- PASS tại `BE/EduMate/EduMate` với `W7_UPGRADE_DB_URL` trỏ catalog `app_test` riêng. `.\gradlew.bat checkstyleMain checkstyleTest pmdMain pmdTest test --tests '*ManualSessionMigrationIntegrationTest' --tests '*PlanningCommandIntegrationTest' --tests '*PlanningEngineTest' --continue`. Test migration 1, PlanningCommand 10, PlanningEngine 12, không có skip trong XML. Lượt này trước thay đổi truyền provenance vào snapshot W6 và giao diện lịch sử.
- PASS tại `FE` với `npm.cmd test -- --run src/views/WeeklyCalendarView.spec.ts src/views/__tests__/PlannerView.spec.ts src/views/__tests__/PlannerFallback.spec.ts src/components/domain/WeekCalendar.review.spec.ts src/utils/planningTime.spec.ts`. 26 test ở 5 file.
- PASS `.\gradlew.bat checkstyleMain checkstyleTest pmdMain pmdTest test --tests '*PlanningSnapshotServiceTest' --tests '*PlanningEngineTrustedFlagsTest' --tests '*PlanningEngineTest' --tests '*PlanningCommandIntegrationTest' --continue` trên MySQL developer. 27 test, 0 skipped. Lượt sau `.\gradlew.bat checkstyleMain checkstyleTest pmdMain pmdTest test --tests '*PlanningQueryIntegrationTest' --tests '*PlanningEngineTrustedFlagsTest' --continue` PASS 5 test, gồm lịch sử MockMvc chính chủ, phân trang, 404 người dùng khác, 401 khi thiếu xác thực và 400 khi size sai.
- PASS `npm.cmd run build` và `npm.cmd run type-check` sau khi thêm màn hình lịch sử.
- PASS sau chặn thao tác Apply trong khi tải lại Draft: `npm.cmd run type-check`, `npm.cmd test -- --maxWorkers=2 src/views/__tests__/PlannerFallback.spec.ts src/views/__tests__/PlannerView.spec.ts` với 22 test và `npm.cmd run build`.
- FAIL lượt FE toàn bộ đầu tiên `npm.cmd test` khi chạy đồng thời với build và Java. 252 test qua, ba ca `authStore`, `appShell` và `apiAppShell` hết timeout 15 giây. Retest `npm.cmd test -- --maxWorkers=2` PASS 257 test ở 33 file sau khi thêm hai ca chuyển giờ. Sau bản sửa focus, `npm.cmd run type-check` và `npm.cmd test -- --maxWorkers=2 src/views/WeeklyCalendarView.spec.ts src/views/__tests__/PlannerView.spec.ts src/views/__tests__/PlannerFallback.spec.ts src/components/domain/WeekCalendar.review.spec.ts src/utils/planningTime.spec.ts src/components/ui/__tests__/uiKit.spec.ts` PASS 34 test ở 6 file.
- PASS `.\gradlew.bat checkstyleTest pmdTest test --tests '*ManualSessionMigrationIntegrationTest'` trên fixture V2 đã mô tả. PASS `.\gradlew.bat checkstyleMain checkstyleTest pmdMain pmdTest test --tests '*ManualSessionRulesTest' --tests '*PlanningEngineTrustedFlagsTest'` 6 test, 0 skipped.
- FAIL lượt browser cuối đầu tiên ở bước fixture `POST /auth/login` HTTP 500 khi chạy song song. QA đọc log backend thấy `CannotAcquireLockException`. Retest browser với fixture chạy tuần tự PASS luồng ghim và lịch sử nêu trên.
- W7-01 chạy `.\gradlew.bat checkstyleMain checkstyleTest pmdMain pmdTest test --tests '*PlanningCommandIntegrationTest' --tests '*ManualSessionRulesTest' --tests '*PlanningEngineTrustedFlagsTest' --continue`. Retest phần W7 có 18 test PASS, 0 skipped và PMD PASS. Lệnh tổng khi đó FAIL do một dòng vượt độ dài trong W8 `CheckInService.java`. Chủ phần W8 đã sửa và kiểm lại trong gate tích hợp.

### Kiểm chứng backend độc lập

PASS `.\gradlew.bat clean check bootJar --continue` trên MySQL 8.4 13677/`edumate_test`, log `.tmp/w78-qa/final-full-gate.log`, XML `.tmp/w78-qa/final-full-build/test-results/test`. 73 suite, 401 test, 390 PASS, 11 skipped, 0 FAIL. Lượt này chạy trước khi thêm `ManualSessionRulesTest`.

Lượt cuối sau W7-01 và bản sửa archive PASS. XML ghi 75 suite, 401 PASS, 11 skip và 0 FAIL. [Lệnh, phân loại skip và bằng chứng](../W8-progress/test-plan-report.md#gate-backend-w7w8-cuối)

## F02 · Kiểm tra migration tích hợp (2026-12-23)

- **PASS — fresh install:** chạy bootJar tại worktree tích hợp với MySQL 8.4, schema cô lập `edumate_f02`; Flyway log ghi áp dụng 15 migration từ schema rỗng tới V14, gồm V10–V14 theo thứ tự. `GET http://127.0.0.1:18089/actuator/health` trả UP. Đây không thay thế kiểm tra nâng cấp có dữ liệu.
- **FAIL lượt đầu, sau đó PASS — nâng cấp có dữ liệu:** `ProgressMigrationIntegrationTest` dùng `W8_UPGRADE_DB_URL=jdbc:mysql://127.0.0.1:13319/app_test`, MySQL 8.4 cô lập. Lượt đầu lỗi Unknown database vì schema chưa được tạo; sau khi tạo schema rỗng và cấp quyền, retest 1 test PASS. Test seed dữ liệu V2 và V10, nâng đến V13 và V14, kiểm dữ liệu lịch/ledger và ràng buộc snapshot.

Lệnh retest tại `BE/EduMate/EduMate`: `.\gradlew.bat test --tests '*PlanningCommandIntegrationTest.rescheduledHistoricalSessionKeepsOriginalProgressAndRejectsCheckIn' --tests '*ProgressMigrationIntegrationTest'`. `DB_URL=jdbc:mysql://127.0.0.1:13319/edumate_test`, `W8_UPGRADE_DB_URL=jdbc:mysql://127.0.0.1:13319/app_test`; credentials nạp vào process từ file cấu hình tạm. Tổng 2 test PASS. Lượt đầu cả hai FAIL: schema nâng cấp chưa tồn tại và assertion F03 so sánh 90 với 120 giữa hai thời điểm; test được sửa để kiểm tra chính xác 120 tại thời điểm phiên dời bắt đầu và mapping planned/eligible về allocation gốc. Không suy diễn từ phép so sánh cũ rằng tổng phút bất biến theo thời gian.

## F02 · Browser regression trên cây tích hợp (2026-12-23)

FE `http://127.0.0.1:15173` dùng API thật `http://127.0.0.1:18089`; fixture riêng. Với `NODE_PATH=D:\\CodeLearning\\NoteRepo\\FE\\node_modules`, chạy các script bản sao tại `%TEMP%\\w78-f02-integrated`:

- **PASS** `node %TEMP%\\w78-f02-integrated\\w7-browser.cjs`: pin, reload, focus và lịch sử revision 2→3; request `89c80d4d-77ac-4fd2-8644-fb036ef2adb7`.
- **PASS** `node %TEMP%\\w78-f02-integrated\\w7-draft-browser.cjs`: sửa draft 10→11, active 9, Apply; request sửa `9d2fdfcc-7d73-422d-822d-177af8bcc9d4`, Apply `8c5a039b-2409-4814-a05d-09a5eac79525`.
- **PASS** `node %TEMP%\\w78-f02-integrated\\w6.cjs` với `W6_SSE_FIXTURE_UI=http://127.0.0.1:15173`, `W6_SSE_FIXTURE_API=http://127.0.0.1:18089`: Generate → SSE 200 → Draft → Apply → reload, run 15 revision 37. Lượt đầu FAIL vì harness chưa đóng modal trước Apply; sau sửa harness retest PASS.
- **FAIL rồi PASS:** W7 lần đầu lỗi login do bản sao harness bị hỏng encoding khi thay URL; khôi phục UTF-8 và retest thành công như trên.

**API SSE riêng:** `node %TEMP%\\w78-f02-integrated\\events.cjs`, run 21, QUEUED/RUNNING/SUCCEEDED, PREPARE → BUILD → CHECK → SAVE, terminal seq 6, fallback=true. Durable GET cho run này NOT RUN vì token fixture không được lưu. Kết quả là stdout harness, không có log file độc lập.

**PASS gate frontend cuối:** Vitest 262/262 test trên 34 file, gồm 4 test F04; `npm.cmd run type-check` PASS; `npm.cmd run build` PASS.

Lệnh FE tại `FE`: `npm.cmd test -- --maxWorkers=2` PASS 262/262; `npm.cmd test -- --maxWorkers=2 src/views/WeeklyCalendarPagination.spec.ts` PASS 4/4 trước tinh chỉnh fixture archived course; phiên bản test cuối được chạy trong full suite 4/4.

## Final Remediation · owner duyệt 2026-12-23

### Frontend

| Kiểm tra | Kết quả | Lệnh từ FE và bằng chứng |
|---|---|---|
| Vitest đầy đủ | PASS | `npm.cmd test -- --maxWorkers=2` trả 0, 34 file và 262 test PASS, không có skip. Phiên chạy 13344. |
| Type-check | PASS | `npm.cmd run type-check` trả 0, phiên chạy 50560. |
| Production build | PASS | `npm.cmd run build` trả 0, phiên chạy 50560. |

FE sẵn có gửi Idempotency-Key trên POST, PATCH và DELETE, giữ key khi retry lỗi mạng hoặc 5xx, và đọc lại revision sau mutation. Không cần thay đổi FE cho hợp đồng lần này.

### MySQL và backend

Chạy từ `BE/EduMate/EduMate` với `DB_URL=jdbc:mysql://127.0.0.1:13319/edumate_test` và `JAVA_TOOL_OPTIONS=-Duser.timezone=UTC`. Credentials lấy từ cấu hình test cục bộ. Các URL nâng cấp opt-in không đặt trong lượt full suite.

```powershell
.\gradlew.bat bootJar checkstyleMain checkstyleTest pmdMain pmdTest test jacocoTestCoverageVerification --continue
```

| Kiểm tra | Kết quả | Bằng chứng |
|---|---|---|
| Full backend suite | PASS | XML trong `build/test-results/test` có 76 suite, 424 PASS, 11 skip có sẵn, 0 FAIL. Năm ca nâng cấp cần schema opt-in và sáu ca provider/native canary/corpus cần cấu hình ngoài. |
| Checkstyle, PMD, JaCoCo verification, bootJar | PASS | Cả main và test qua Checkstyle và PMD. Lệnh Gradle trên trả 0. |
| W7-02 trên MySQL | PASS | `ManualIdempotencyIntegrationTest` 19/19 trong lượt full gate, gồm 5 ca mới. Kiểm key thiếu/trống/quá dài, replay ba thao tác, đổi payload/If-Match/method, cạnh tranh cùng key và lỗi sau flush receipt. |
| W7-03 validator | PASS | `ManualSessionRulesTest` 2/2 trong lượt full gate. Kiểm nghỉ 14/15 phút, overlap một phút, deadline, cap và effort dù có override giờ bận. |
| F03 trên MySQL | PASS | `PlanningCommandIntegrationTest` 14/14 trong lượt full gate, gồm hai ca lịch sử/phiên tương lai. Xem [đối chiếu D-09](../W8-progress/test-plan-report.md#final-remediation--owner-duyệt-2026-12-23). |

Các lượt trước gate cuối có FAIL khi fixture W7-02 chọn phiên bắt đầu đúng giờ kiểm thử nên bị bảo vệ, và khi đọc sai kiểu timestamp của MySQL. Sửa fixture rồi chạy lại. Các lượt F03 đầu cũng phát hiện candidate chưa cấp ID mới và PMD báo complexity. Sau khi chuyển việc chọn ID sang bước chuẩn bị candidate và giảm complexity, lượt targeted và full gate đều PASS.

### W7-02/W7-03 qua API thật

**PASS**. Chạy `node "$env:TEMP\edumate-f02-qa\w702-api.cjs"` với JAR cuối tại `127.0.0.1:18089`, MySQL `127.0.0.1:13319/edumate_f02` và tài khoản giả lập. POST, PATCH và DELETE với command hợp lệ trả 400 `VALIDATION_FAILED` trong envelope khi thiếu key, key trống hoặc dài 129 ký tự. Busy overlap trả 409 `BUSY_CONFLICT` trước khi có xác nhận fingerprint. Hai POST xác nhận cùng fingerprint và key gửi đồng thời trả cùng receipt, chỉ tạo một revision, một receipt và một audit. Plan 26, revision 97, request `01eabf99-50d3-4ff1-b47b-9a21eeb61584` và `c2a7df95-14e9-4bb3-9fae-6792ac75aeb3`. Harness dùng SELECT kiểm đếm dữ liệu sau commit. Lượt đầu FAIL ở đăng nhập với lỗi lock khi hai harness cùng khởi tạo fixture. Retest tuần tự PASS.

### Targeted W7-02/W7-03 trên MySQL

**PASS 21/21**, 0 skip. Cùng datasource và timezone như full gate. XML full gate đã được sao lưu vào `%TEMP%\edumate-w702-full-xml` trước lượt targeted. XML tại `build/test-results/test` sau lượt targeted gồm 19 ca idempotency và 2 ca validator.

```powershell
.\gradlew.bat test --tests '*ManualIdempotencyIntegrationTest' --tests '*ManualSessionRulesTest'
```

## F01 — Backend CI và môi trường MySQL

**PASS trên feature branch** tại commit `69a2907fa88a5cf97c4f8bc1050449e877ae91c0`: [GitHub Actions 51351431111](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/51351431111) hoàn tất job verify thành công, gồm probe quyền, `./gradlew --no-daemon clean check bootJar` và upload report. Artifact có 435 test: 424 PASS, 11 SKIPPED, 0 FAIL. Đối chiếu ID với [run gốc 51342405462](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/51342405462): 15/15 test từng FAIL nay PASS, tập 11 skip không đổi, không thêm hoặc thiếu ID. [Run baseline merge-ref 51347996757](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/51347996757) cũng FAIL cùng tập test. PR #13 đã merge trước bản sửa; push lên feature branch không cập nhật `main` hay historical head `539bf8c` của PR.

| Kiểm tra | Kết quả | Bằng chứng |
|---|---|---|
| Baseline sạch, MySQL 8.4.13 đúng digest, UTC, cổng 13332 | FAIL như dự kiến | 435 test: 409 PASS, 15 FAIL, 11 SKIPPED; `D:/CodeLearning/f01-baseline-exact-utc/output.log` và `test/`. MySQL `max_connections=151`, peak 152 gồm kết nối admin, 13 kết nối bị từ chối. |
| Targeted năm lớp, MySQL 8.4.9, UTC, cổng 13330 | PASS | 41/41, 0 skip; số test từng lớp theo thứ tự brief 5/19/4/8/5. XML `D:/CodeLearning/f01-targeted-utc/test`; đủ 15 ID từng FAIL. |
| Full local, MySQL 8.4.9, UTC, cổng 13331 | PASS với giới hạn wrapper | Gradle báo `BUILD SUCCESSFUL in 4m48s`, 76 suite, 424 PASS, 11 skip như baseline, 0 FAIL; Checkstyle, PMD, bootJar và JaCoCo report PASS. Wrapper PowerShell trả 1 do chuyển hướng stderr; không coi đó là exit 0 của wrapper. Peak 41 kết nối, không có lỗi giới hạn kết nối. |
| Full native MySQL 8.4.13 đúng digest, UTC, cổng 13333 | PASS | Commit `69a2907`, `.\gradlew.bat --no-daemon clean check bootJar` exit 0, BUILD SUCCESSFUL trong 3m24s, 13 task; 435 test: 424 PASS, 11 skip đúng baseline, 0 failure/error; peak 41 kết nối. Log `D:/CodeLearning/f01-reverify.log`, XML `BE/EduMate/EduMate/build/test-results/test`. |
| JaCoCo verification riêng | PASS | Task trả exit 0, nhưng build không cấu hình ngưỡng coverage; kết quả này không chứng minh đạt ngưỡng coverage. |

Nhóm A: 10 test lock báo `BadSqlGrammarException` bọc `SQLSyntaxErrorException: SELECT command denied` cho `ci_user` trên `performance_schema.data_lock_waits`. Probe chẩn đoán MySQL 8.4.9 ghi 1142/42000. Workflow dùng admin chỉ cấp SELECT trên `data_lock_waits` và `data_locks`, sau đó probe bằng tài khoản test; suite tiếp tục chạy với tài khoản cô lập.

Nhóm B: `Failed to load ApplicationContext` → `Refusing course test startup: cannot verify test datasource` tại `CourseTestDatasourceInitializer.java:27` → `SQLNonTransientConnectionException: Too many connections` khi mở kết nối tại dòng 22; bốn test còn lại gặp Spring context failure threshold. Probe chẩn đoán 8.4.9 ghi 1040/08004; artifact gốc không in mã này. `src/test/resources/spring.properties` giới hạn cache context còn 4 để context cũ và pool được đóng. Không thay đổi kiểm tra an toàn datasource, business logic, assertion hay quality gate.

11 skip baseline gồm năm migration cần catalog upgrade riêng (`ManualSessionMigrationIntegrationTest`, `PlanningMigrationIntegrationTest`, `PlanningRunMigrationIntegrationTest`, `ProgressMigrationIntegrationTest`, `TaskMigrationIntegrationTest`) và sáu provider/native canary/corpus opt-in (`MultiAgentNativeCanaryTest` 1, `PlanningNativeToolCanaryTest` 3, `PlanningProviderCorpusTest` 1, `PlanningProviderTest` 1).

Workflow thay đổi: `.github/workflows/backend-ci.yml`. Baseline và full native chạy từ `BE/EduMate/EduMate` với datasource MySQL test cô lập tại các cổng trong bảng trên:

```powershell
$env:JAVA_TOOL_OPTIONS = '-Duser.timezone=UTC'
.\gradlew.bat --no-daemon clean check bootJar
```

Bằng chứng vòng đời pool ở baseline: 16 pool được khởi tạo và chỉ đóng qua JVM shutdown hook; lượt candidate ghi peak 41 kết nối. Các số liệu này củng cố tác động của giới hạn cache context đối với tài nguyên kết nối test.

Các lệnh targeted và JaCoCo tương ứng:

```powershell
.\gradlew.bat --no-daemon clean test --tests '*ArchivePreparationIntegrationTest' --tests '*PlanningApplyConcurrencyIntegrationTest' --tests '*PlanningQueueConsistencyIntegrationTest' --tests '*PlanningWorkerRaceIntegrationTest' --tests '*TaskApiIntegrationTest'
.\gradlew.bat --no-daemon jacocoTestCoverageVerification
```
