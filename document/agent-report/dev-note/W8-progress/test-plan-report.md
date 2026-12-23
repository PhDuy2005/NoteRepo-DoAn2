# W8 · Test Plan / Report

[Chỉ mục](../W8-progress.md)

## Test Plan

Theo [kế hoạch kiểm thử W8](../../dev-plan/W8-progress/test-plan-report.md#test-plan).

## Test Report

Các lượt thử nền tảng và tích hợp V13 dưới đây được lưu làm bằng chứng lịch sử. Kết quả sau khi owner duyệt W8-01/02/03 nằm ở [backend V14](#backend-sau-quyết-định-w8-010203) và [kiểm độc lập luồng ghi](#kiểm-độc-lập-luồng-ghi).

### Giao diện

- PASS từ `FE` với `npm.cmd run type-check`, `npm.cmd run build` và `npm.cmd test -- --maxWorkers=2` (258/258, 33 file). Lượt suite đầu có 257 PASS và 1 FAIL do test giữ wrapper input cũ sau khi thông báo validation render. Test hiện tìm input lại theo DOM mới và kiểm submit 0 phút còn lại độc lập 25 phút thực học. Retest toàn bộ PASS.
- PASS test tập trung `npm.cmd test -- --maxWorkers=2 src/components/domain/__tests__/domainComponents.spec.ts src/views/WeeklyCalendarView.spec.ts src/__tests__/apiAppShell.spec.ts` (10 test, 3 file).
- PASS Chromium, `node .tmp/w78-qa/w8-browser.cjs` trên frontend API và MySQL 13677/`w78_browser`. Hoàn thành một chạm, học một phần và bỏ lỡ đều lưu. Harness chủ động bỏ phản hồi HTTP đã commit cho partial, kiểm form giữ 12 phút đã học/63 phút ước lượng, và thử lại với cùng key. Plan 45 có ledger version 3, tổng thực tế 42 phút và task còn 138 phút. Tải lại lịch và mở `/progress` hiển thị tiến độ và gợi ý. Request retry `dca90e97-b2e2-4fdd-94e4-f14e9ccc9a47`. Bằng chứng `.tmp/w78-qa/w8-browser.log`, `.tmp/w78-qa/w8-check-in-live.png` và `.tmp/w78-qa/w8-progress-live.png`. Lượt đầu harness dùng selector tên dialog chưa khớp và hết thời gian chờ, log `.tmp/w78-qa/w8-browser-locator-initial.log`.

Lượt kiểm thử có chọn lọc ngày 2026-12-23 trên cây `95bb585` cùng thay đổi W7/W8. MySQL 8.4.13 dành riêng cho W8 ở cổng 13678. Kiểm tra Spring dùng `edumate_test`. Kiểm thử nâng cấp dùng `app_test`.

Từ gốc repo, nạp cấu hình MySQL dev cục bộ, sau đó chạy Gradle trong `BE/EduMate/EduMate`.

```powershell
. .tmp/w78-w8-dev/env.ps1
$env:W8_UPGRADE_DB_URL = $env:DB_URL -replace '/edumate_test', '/app_test'
Push-Location BE/EduMate/EduMate
try { .\gradlew.bat test --tests '*WeeklyProgressFactsTest' --tests '*SessionOutcomeTest' --tests '*PlanningSnapshotServiceTest' --tests '*PlanningQueryServiceTest' --tests '*PlanningQueryIntegrationTest' --tests '*ProgressMigrationIntegrationTest' } finally { Pop-Location }
```

Gradle exit code **0**, 8 ca trong 6 suite, 0 lỗi, 0 skip theo XML. Các ca này chỉ xác minh phạm vi trong bảng.

| Phạm vi | Kết quả | Bằng chứng |
|---|---|---|
| T1/T2, actualMinutes và ngưỡng partial | PASS | `SessionOutcomeTest` 2 ca. COMPLETED lấy thời lượng, MISSED lấy 0, partial 1/59 hợp lệ và 0/60 bị từ chối với phiên 60 phút. |
| T1 hạch toán task, T2 quyền ghi, T3 replay/rollback | NOT RUN | Chờ API ghi, hạch toán và khóa tuần. |
| T4 tỷ lệ D-09 trong domain | PASS | `WeeklyProgressFactsTest` 2 ca. 2/5, partial 12 phút, dedup logical ID, chưa báo cáo nằm trong mẫu số và early complete trả null khi chưa có phiên kết thúc. |
| T4/T5 truy vấn lịch sử và projection | PASS | `PlanningQueryIntegrationTest` 1 ca qua Spring/MySQL và MockMvc. Kiểm biên bắt đầu, revision đổi và allocation snapshot gốc, query theo chủ sở hữu, projection partial và không gắn vào phiên khác khung giờ. |
| T4 GET progress và T5 chốt/snapshot/restart | NOT RUN | Chờ W8-03. |
| T6 component và lịch tuần | PASS | 8 ca trên 2 file Vitest, gồm kiểm biên partial và hồi quy lịch tuần. |
| T6 trình duyệt với API thật, tải lại, mất phản hồi | NOT RUN | Chờ luồng ghi và tổng kết. |
| TX migration và ràng buộc | PASS | `ProgressMigrationIntegrationTest` 1 ca. V2 có người dùng, V10 có lịch/active pointer, nâng qua V13. Kiểm dữ liệu cũ, FK ghép, check constraint và unique ledger. |
| TX đọc revision, cách ly owner và reservation | PASS | `PlanningQueryIntegrationTest`, `PlanningQueryServiceTest` và `PlanningSnapshotServiceTest`, mỗi suite 1 ca. |
| TX cạnh tranh Check-in/Apply/W7 và review transaction ghi | NOT RUN | Transaction ghi và fixture hai kết nối chưa có. |

Tại `FE`, `npm.cmd run type-check` **PASS** (exit code 0). `npm.cmd test -- --run src/components/domain/__tests__/domainComponents.spec.ts src/views/WeeklyCalendarView.spec.ts` **PASS** (2 file, 8 ca, exit code 0). Build FE và browser E2E **NOT RUN** trong lượt W8 dev đang báo cáo.

Lượt `.\gradlew.bat checkstyleMain checkstyleTest pmdMain pmdTest` đầu tiên **FAIL** (exit code 1). W8 sửa thứ tự import và thay literal đường dẫn lặp bằng hằng số. Ba vi phạm PMD trong các thay đổi W7 đã chuyển cho Terra W7. Lượt sau dùng cùng datasource tích hợp và chạy lệnh dưới đây từ thư mục backend, **PASS** (exit code 0).

```powershell
.\gradlew.bat checkstyleMain checkstyleTest pmdTest test --tests '*WeeklyProgressFactsTest' --tests '*SessionOutcomeTest' --tests '*PlanningSnapshotServiceTest' --tests '*PlanningQueryServiceTest' --tests '*PlanningQueryIntegrationTest'
```

Lượt sau dùng schema đã nâng cấp. Kiểm migration đã PASS một lần trên catalog riêng trống theo lệnh ở trên. Kết quả `pmdMain` của toàn cây nằm trong lượt QA tích hợp bên dưới.

### Kiểm chứng tích hợp độc lập

QA chạy trên MySQL 8.4.13 tại `127.0.0.1:13677`. Backend tại `127.0.0.1:18787`, Vite tại `127.0.0.1:15187` chuyển request tới backend này. Flyway và Hibernate xác nhận schema thực tế của ứng dụng là `w78_browser`. Lượt Gradle tích hợp dùng `edumate_test`, riêng lượt nâng cấp dùng `app_test`.

| Phạm vi | Kết quả | Bằng chứng |
|---|---|---|
| T6 · Hiển thị check-in đã tồn tại và cách ly chủ sở hữu | PASS | `node .tmp/w78-qa/w8-ledger.cjs` từ gốc repo, exit 0. QA thêm ledger giả lập trực tiếp vào schema cô lập cho allocation 519. API trả PARTIALLY_COMPLETED và 12 phút cho chủ sở hữu, 404 cho người dùng khác. Trình duyệt hiển thị “Một phần” trên lịch. [Log](../../../../.tmp/w78-qa/w8-ledger-final.log) · [Ảnh](../../../../.tmp/w78-qa/w8-seeded-projection.png) |
| T6 · Ghi check-in, cập nhật task và tổng kết, tải lại, mất phản hồi | NOT RUN | Chờ hợp đồng ghi và tổng kết W8-01/02/03. |
| TX · Nâng cấp V2 → V10 → V13 và T4 · tính tỷ lệ trong domain | PASS | Gradle exit 0, 3 ca qua 2 suite, 0 skip. Bảo toàn người dùng V2 và lịch V10. Kiểm FK, duy nhất check-in, credit và D-09. [Log](../../../../.tmp/w78-qa/final-build.log) · [XML](../../../../.tmp/w78-qa/final-build/test-results/test) |
| Gate backend tích hợp | PASS | Gradle exit 0, 73 suite, 401 ca gồm 390 PASS và 11 skip, 0 lỗi. Checkstyle, PMD, JaCoCo và bootJar đều PASS. Kiểm migration opt-in ở dòng trên chạy riêng. [Log](../../../../.tmp/w78-qa/final-full-gate.log) · [XML](../../../../.tmp/w78-qa/final-full-build/test-results/test) |

Lệnh backend thực tế từ `BE/EduMate/EduMate` sau khi nạp `.tmp/w78-qa/env.ps1` từ gốc repo. Gradle init script định tuyến thư mục build riêng để giữ kết quả từng lượt.

```powershell
$qaDir = (Resolve-Path '../../../.tmp/w78-qa').Path
$env:W78_QA_BUILD = "$qaDir/final-build"
$env:W8_UPGRADE_DB_URL = 'jdbc:mysql://127.0.0.1:13677/app_test'
.\gradlew.bat -I "$qaDir/build.init.gradle" --project-cache-dir "$qaDir/final-cache" --no-daemon --console=plain bootJar test --tests '*ProgressMigrationIntegrationTest' --tests '*WeeklyProgressFactsTest'

Remove-Item Env:W8_UPGRADE_DB_URL
$env:W78_QA_BUILD = "$qaDir/final-full-build"
.\gradlew.bat -I "$qaDir/build.init.gradle" --project-cache-dir "$qaDir/final-full-cache" --no-daemon --console=plain clean check bootJar --continue
```

Lượt đầu đọc ledger trên artifact trung gian trả 500. Sau khi build lại, kiểm thử HTTP và trình duyệt PASS như trên. Hai phiên khởi tạo fixture chạy song song từng gặp lỗi khóa ở bước đăng nhập. Chạy lần lượt các fixture đã qua bước này. Bảng đối chiếu [QA W7/W8](../../../../.tmp/w78-qa/independent-matrix.md) ghi các ca chưa chạy cùng phần còn chờ quyết định.

### Đọc D-09 tại cutoff tường minh

Sau lượt QA tích hợp, bổ sung `WeeklyProgressReader` dùng cùng owner, plan, biên tuần và `asOf` khi đọc allocation đã commit và ledger. Lượt kiểm MySQL minh hoạ một ledger partial 12 phút có `recorded_at=10:30`. Đổi active revision lúc 09:30 với logical ID cũ. Cutoff 09:59:59 trả D=0 và tỷ lệ null; 10:29:59 giữ đúng allocation thực thi trong revision cũ, D=1, tỷ lệ 0 và partialActualMinutes=0; tại 10:30, cùng allocation và tỷ lệ nhưng partialActualMinutes=12. Chủ sở hữu khác không đọc được allocation này. Fixture được tạo trực tiếp qua SQL trong test; đây là phép kiểm đọc lịch sử theo cutoff, chưa kiểm chính sách nhận báo cáo sau khi đóng tuần.

Từ root repo:

```powershell
. .tmp/w78-w8-dev/env.ps1
$env:W78_QA_BUILD = (Join-Path (Resolve-Path .tmp/w78-w8-dev).Path 'asof-build')
$w8Init = (Resolve-Path .tmp/w78-qa/build.init.gradle).Path
$w8Cache = (Join-Path (Resolve-Path .tmp/w78-w8-dev).Path 'asof-cache')
Push-Location BE/EduMate/EduMate
try { .\gradlew.bat -I $w8Init --project-cache-dir $w8Cache --console=plain checkstyleMain checkstyleTest pmdMain pmdTest test --tests '*PlanningQueryIntegrationTest' --tests '*WeeklyProgressFactsTest'; $w8Exit=$LASTEXITCODE } finally { Pop-Location }
```

Lượt đầu lệnh Gradle sai thứ tự tham số; sửa lại lệnh trên. Lượt đầu chạy đúng lệnh gặp connection refused do MySQL 13678 đã shutdown. Khởi động lại instance kiểm thử riêng bằng data directory cũ, xác nhận lại cổng/schema và chạy lại. **PASS**, Gradle exit 0, 3 ca (1 integration, 2 unit), không skip. Các gate Checkstyle/PMD main/test cũng **PASS**. [XML](../../../../.tmp/w78-w8-dev/asof-build/test-results/test). Test tích hợp chạy trong transaction fixture có sẵn; kiểm đúng phép đọc cutoff và kết quả theo owner, chưa kiểm REPEATABLE_READ với hai kết nối cạnh tranh. Snapshot cuối tuần, ledger version, GET tổng kết và workflow chốt vẫn **NOT RUN**.

### Backend sau quyết định W8-01/02/03

MySQL 8.4.13 tại `127.0.0.1:13678/edumate_test`, đã áp dụng V14 trên schema dev riêng. Kiểm tra datasource của Spring trước khi ghi fixture. Các ca sử dụng phiên và task giả lập, clock kiểm soát và transaction rollback hoặc dọn fixture theo owner. Từ thư mục gốc repo:

```powershell
. .tmp/w78-w8-dev/env.ps1
$env:W78_QA_BUILD = (Join-Path (Resolve-Path .tmp/w78-w8-dev).Path 'write-build')
$w8Init = (Resolve-Path .tmp/w78-qa/build.init.gradle).Path
$w8Cache = (Join-Path (Resolve-Path .tmp/w78-w8-dev).Path 'write-cache')
Push-Location BE/EduMate/EduMate
try { .\gradlew.bat -I $w8Init --project-cache-dir $w8Cache --console=plain --continue checkstyleMain checkstyleTest pmdMain pmdTest test --tests '*ProgressCommandIntegrationTest' --tests '*PlanningQueryIntegrationTest' --tests '*WeeklyProgressFactsTest' --tests '*SessionOutcomeTest'; $w8Exit=$LASTEXITCODE } finally { Pop-Location }
```

**PASS**, Gradle exit 0, 9 ca qua 4 suite, 0 skip. Checkstyle/PMD main/test **PASS**. Lượt đầu kiểm tĩnh **FAIL** do thứ tự import, độ dài dòng và complexity ở chuẩn hóa payload, đã sửa và chạy lại. [XML](../../../../.tmp/w78-w8-dev/write-build/test-results/test).

| Phạm vi | Kết quả | Bằng chứng |
|---|---|---|
| T1 hạch toán và tự hoàn tất | PASS | MySQL: remaining 55 → 25 → 13 → 13 → 0; actual cuối 30, credit 13. Ước lượng gửi 30, remaining cập nhật theo actual 12. Check-in lịch sử sau archive vẫn giữ archivedAt. |
| T2 nhập actual và biên chốt | PASS | Kiểm các giá trị partial 0/1/59/60, actual mâu thuẫn, từ chối JSON số lẻ và chuỗi số. Nhận đúng startAt, từ chối lệnh mới đúng biên chốt theo Asia/Ho_Chi_Minh. |
| T3 replay và rollback | PASS | Gửi lại partial bằng key khác nhận receipt gốc. Dùng lại key với nội dung khác trả lỗi. Giả lập lỗi sau khi flush receipt, xác minh ledger, task, trạng thái hoàn tất, receipt và cả hai version cùng rollback. |
| T4 tuần mở và tuần đã chốt | PASS | Tuần mở: 1/3, planned 150 phút, early complete giữ tỷ lệ null khi chưa phiên nào kết thúc. Sau chốt: 2/5, actual 72, partial 12, missed 1. Phiên chưa báo cáo có trong mẫu số và không thành MISSED. |
| T5 job và snapshot | PASS | Gọi job hai lần tại biên tuần qua service thật, MySQL có đúng một snapshot; lần đọc mới trả đúng dữ liệu snapshot với ledgerVersion 4. Kiểm cutoff sau đổi active revision giữ allocation gốc trong `PlanningQueryIntegrationTest`. |
| TX truy vấn và giao dịch | PASS | Repository chứa mọi truy vấn. `CheckInService.record` điều phối transaction chung và khóa profile. Vi phạm cố ý ở bước ghi receipt rollback ở MySQL thật. |

### Kiểm độc lập luồng ghi

Các lệnh Node chạy từ gốc repo trên môi trường QA có MySQL cô lập. Mã request và fixture nằm trong log tương ứng.

| Ca | Kết quả | Lệnh và bằng chứng |
|---|---|---|
| T1/T4 · Hạch toán, tổng kết và estimate sau credit | PASS | `node .tmp/w78-qa/w8-accounting.cjs`. Remaining 90 → 60 → 48 → 48, estimate patch sau credit bị từ chối với 409. [Log](../../../../.tmp/w78-qa/w8-accounting.log) |
| T2 · Ranh giới miền giá trị và quyền ghi | PASS | `node .tmp/w78-qa/w8-boundaries.cjs`. Draft và tương lai bị từ chối. Partial 0/30 bị từ chối và 1/29 hợp lệ trong phiên 30 phút. Kiểm actual 30/credit 10 và task tự hoàn tất. [Log](../../../../.tmp/w78-qa/w8-boundaries.log) |
| T3 · Cạnh tranh hai lệnh cùng logical ID | PASS | `node .tmp/w78-qa/w8-concurrent.cjs`. Hai key và outcome khác nhau trả 201/409, chỉ có một ledger, một credit, một lần tăng version. [Log](../../../../.tmp/w78-qa/w8-concurrent.log) |
| T5 · Chốt, replay, restart | PASS | `node .tmp/w78-qa/w8-finalization.cjs`. Kiểm chốt, từ chối ghi mới sau chốt, replay hợp lệ và snapshot/ledgerVersion còn nguyên sau khi khởi động lại backend. [Log](../../../../.tmp/w78-qa/w8-finalization.log) |
| T5 · Archive và Apply với ledger thực | PASS | `node .tmp/w78-qa/w8-archive.cjs`, exit 0, backend JAR và MySQL 13677/`w78_browser`. Gọi `archive-impact`, `archive-plan-drafts` và `archive-and-apply`. Active 197 → 198, bỏ 5 phiên tương lai, giữ đúng allocation gốc 992 trong ledger. Course và task được archive, remaining giữ 168, tổng actual và partial giữ 12 phút, ledger version 1, replay trả receipt gốc. Request Apply `571dca2c-c93b-47b4-924c-689c4378afe3`. [Log](../../../../.tmp/w78-qa/w8-archive-final.log) · [Khởi động backend](../../../../.tmp/w78-qa/completion-be-runtime.log) |
| T6 · Browser với API và mất phản hồi | PASS | `node .tmp/w78-qa/w8-browser.cjs`. Hoàn tất một chạm, partial và missed; phản hồi thành công của backend bị chặn ở browser, retry cùng key, tải lại lịch và tổng kết. [Log](../../../../.tmp/w78-qa/w8-browser.log) · [Check-in](../../../../.tmp/w78-qa/w8-check-in-live.png) · [Tổng kết](../../../../.tmp/w78-qa/w8-progress-live.png) |
| TX · Check-in đối đầu Apply và W7 | PASS | `node .tmp/w78-qa/w78-races.cjs`. Bốn tình huống cưỡng bức thứ tự; mỗi lần xác nhận có hai kết nối chờ khóa owner trước khi thả barrier. [Log](../../../../.tmp/w78-qa/w78-races.log) |
| TX · Upgrade V2 → V10 → V13 → V14 | PASS | `ProgressMigrationIntegrationTest` trong lượt `release-gate`, với `W8_UPGRADE_DB_URL=jdbc:mysql://127.0.0.1:13680/app_test`. XML xác nhận Flyway tới V14, 1 ca chạy, 0 skip, 0 lỗi. Lượt `release-gate` có lỗi ở suite khác và PMD. [XML migration](../../../../.tmp/w78-qa/release-build/test-results/test/TEST-com.uit.se.doan2.edumate.ProgressMigrationIntegrationTest.xml) · [Log](../../../../.tmp/w78-qa/release-gate.log) |

### Archive và chốt tuần trong MySQL

Tại thư mục backend, với env `.tmp/w78-w8-dev/env.ps1` trỏ `127.0.0.1:13678/edumate_test`, `$init` là đường dẫn tuyệt đối đến `.tmp/w78-qa/build.init.gradle`, `$dev` là đường dẫn tuyệt đối đến `.tmp/w78-w8-dev`:

```powershell
$env:W78_QA_BUILD = "$dev/archive-finish-final-build"
.\gradlew.bat -I $init --project-cache-dir "$dev/archive-finish-cache" --console=plain --continue checkstyleMain checkstyleTest pmdMain pmdTest test --tests '*PlanningQueryServiceTest' --tests '*PlanningQueryIntegrationTest' --tests '*ProgressCommandIntegrationTest' --tests '*ArchivePreparationIntegrationTest' --tests '*ArchiveReceiptFaultIntegrationTest' --tests '*PlanningEngineTrustedFlagsTest'
```

**PASS**, exit 0, 17 ca qua 6 suite, 0 lỗi, 0 skip. Checkstyle và PMD main/test đều qua. Sau archive/Apply, FK của ledger vẫn trỏ revision lúc thực thi, replay giữ receipt cũ và remaining giữ 43. Gọi finalizer ghi snapshot với 1 phiên, 30 phút kế hoạch, 12 phút partial và ledger version 1. Fixture riêng archive course sau khi chốt giữ snapshot đã lưu. Lượt trước 17 ca đều qua, PMD test báo literal `code` lặp và đã được sửa. [Log lượt cuối](../../../../.tmp/w78-w8-dev/archive-finish-final.log) · [XML](../../../../.tmp/w78-w8-dev/archive-finish-final-build/test-results/test)

### Gate backend W7/W8 cuối

Chạy tại `BE/EduMate/EduMate` trên MySQL 8.4.13 cô lập ở `127.0.0.1:13677/edumate_test`.

```powershell
$qaDir = (Resolve-Path '../../../.tmp/w78-qa').Path
. "$qaDir/env.ps1"
Remove-Item Env:W4_UPGRADE_DB_URL,Env:W5_UPGRADE_DB_URL,Env:W6_UPGRADE_DB_URL,Env:W7_UPGRADE_DB_URL,Env:W8_UPGRADE_DB_URL -ErrorAction SilentlyContinue
$env:W78_QA_BUILD = "$qaDir/final-acceptance-build"
.\gradlew.bat -I "$qaDir/build.init.gradle" --project-cache-dir "$qaDir/final-acceptance-cache" --no-daemon --console=plain clean check bootJar --continue
```

**PASS**, exit 0, 75 suite, 412 ca gồm 401 PASS, 0 FAIL và 11 skip. Checkstyle và PMD main/test, JaCoCo và `bootJar` đều qua. JAR có cùng SHA-256 với JAR đã chạy ca archive HTTP. Trong các ca skip ở gate này có 5 ca migration cần catalog riêng (W4–W8) và 6 ca gọi provider thật. Migration W7 và W8 có lượt PASS trên catalog riêng nêu trong hai báo cáo. [Log](../../../../.tmp/w78-qa/final-acceptance-gate.log) · [XML](../../../../.tmp/w78-qa/final-acceptance-build/test-results/test) · [Migration W7](../W7-manual-edit/test-plan-report.md#test-report)

## F02 · Cross-wave API trên cây tích hợp (2026-12-23)

Các lệnh chạy bằng bản sao harness trong `%TEMP%\\edumate-f02-qa`, API `127.0.0.1:18089`, MySQL 8.4 schema `edumate_f02` cô lập. Fixture tài khoản và dữ liệu giả lập tạo qua API; các ca quá khứ dùng SQL điều chỉnh thời điểm trên fixture để kiểm tra, không phải kiểm thử toàn bộ quá trình bằng UI. Archive apply được bật trong runtime thử nghiệm.

- **PASS** `node %TEMP%\\edumate-f02-qa\\w7-version.cjs`: draft, Apply, regenerate và active edit làm draft cũ trả STALE_INPUT.
- **PARTIAL** `node %TEMP%\\edumate-f02-qa\\w7-api.cjs`: lifecycle revision, busy confirmation/replay/Apply và pin→regenerate giữ allocation/audit PASS; case cạnh tranh revision FAIL `fetch failed` khi chạy song song, chưa retest độc lập.
- **PASS** `node %TEMP%\\edumate-f02-qa\\w8-finalization.cjs`: check-in, remaining effort, ledger, replay, tuần đóng và từ chối check-in mới. `node %TEMP%\\edumate-f02-qa\\w8-finalization.cjs --verify` sau restart API xác nhận snapshot và ledger version không đổi.
- **PASS** `node %TEMP%\\edumate-f02-qa\\w8-archive.cjs`: archive và Apply giữ revision lịch sử, ledger, remaining và summary; check-in replay giữ kết quả. Request archive `b1e6d45e-91bc-4938-b9ba-9b1de261d644`.
- **PASS** `node %TEMP%\\edumate-f02-qa\\checkin-stale.cjs`: check-in thay đổi input, Apply draft cũ trả 409 STALE_PLAN; request check-in `e987fd87-4906-4491-9c7f-b5a86c66bab4`, Apply `985891bf-772f-489b-af1d-e0b2b4bfe8fd`.

Đây là bằng chứng API và SQL fixture; kết quả browser được ghi riêng. Các harness tạm không thuộc sản phẩm.

## F02 · Browser W8 trên cây tích hợp (2026-12-23)

**PASS** `node %TEMP%\\w78-f02-integrated\\w8-browser.cjs`, `NODE_PATH=D:\\CodeLearning\\NoteRepo\\FE\\node_modules`: một chạm, partial, missed, giả lập mất response thực rồi retry cùng key, reload và trang progress; plan 15, request retry `2153e547-6ccf-45b4-84d4-c417959ad338`. Fixture tạo qua API, thời điểm phiên điều chỉnh qua SQL trên MySQL schema cô lập. Lượt đầu FAIL do URL progress cũ trong harness; sửa URL ở bản sao tạm và retest PASS. Bằng chứng là stdout harness; không có log file độc lập.

### Gate backend remediation — các lượt trước retest cuối

- **FAIL** lượt full đầu: thiếu quyền đọc `performance_schema.data_lock_waits` và cạn MySQL connections (max 151, quan sát Threads_connected 152). Đã cấp SELECT cho fixture user và tăng max_connections động lên 400; không sửa test hay restart dữ liệu.
- **FAIL** lượt full thứ hai: 414 test, 395 PASS, 9 FAIL, 10 skipped; `checkstyleTest` FAIL do thứ tự import. XML được người chạy lưu tại `.tmp/f03-second-gate`. Đã sửa thứ tự import; retest cuối dùng timezone UTC và không chạy lại migration opt-in trên schema đã có dữ liệu. Không coi hai lượt này là PASS.

**PASS retest độc lập W7 API:** hai lượt trước case cạnh tranh FAIL `fetch failed` vì URL cũ 18787 còn hardcode trong case; nguyên nhân được xác định qua source harness, không phải kết luận do tải đồng thời. Sau khi sửa riêng URL bản sao tạm thành 18089, `node %TEMP%\\edumate-f02-qa\\w7-api.cjs` PASS toàn bộ các ca được in; cạnh tranh trả đúng 201 và 409 STALE_REVISION, winner revision 87, request `3d4398ae-42ca-4775-a242-173bf4f46278` và `fa4895ec-9dd8-465f-ac9c-56ef9b5bc364`.

**PASS gate backend cuối:** tại `BE/EduMate/EduMate`, `.\\gradlew.bat checkstyleMain checkstyleTest pmdMain pmdTest test jacocoTestCoverageVerification bootJar --continue`; `DB_URL=jdbc:mysql://127.0.0.1:13319/edumate_test`, `JAVA_TOOL_OPTIONS=-Duser.timezone=UTC`, không đặt `W8_UPGRADE_DB_URL` (upgrade chạy riêng như báo cáo W7). 75 suite, 414 test: 403 PASS, 11 skipped, 0 FAIL; Checkstyle, PMD, JaCoCo verification, bootJar PASS. XML `BE/EduMate/EduMate/build/test-results/test`. PlanningApplyConcurrency 18/18, ArchivePreparation 5/5, ProgressCommand 5/5, PlanningCommand 13/13. Hai gate trước FAIL, 20 và 9 test thất bại tương ứng; XML tại `.tmp/f03-first-gate`, `.tmp/f03-second-gate` trong worktree tích hợp.

11 skip gồm 5 migration opt-in cần catalog riêng (W8 upgrade đã PASS riêng), 6 real-provider opt-in; không xem skip là PASS. `PlanningWorkerIntegrationTest` trong gate cuối bao phủ terminal và provider fallback. SSE run 21 đã nêu ở báo cáo W7; durable GET riêng của run đó NOT RUN.

## Final Remediation · owner duyệt 2026-12-23

Xem [gate frontend và backend](../W7-manual-edit/test-plan-report.md#final-remediation--owner-duyệt-2026-12-23) cho cùng cây mã. Phần dưới ghi riêng luồng W6–W8 và kiểm F03 trên API, trình duyệt và MySQL.

### F03 trên MySQL

**PASS**. Hai ca `rescheduledHistoricalSessionCreatesIndependentCheckInAndProgress` và `futureRescheduleKeepsLogicalIdentity` qua lượt targeted và qua full gate. So sánh original allocation trước/sau, ID gốc và mới, eligibility và mã lỗi trước startAt, ledger attribution, replay, remaining và summary ở endAt. [AC và giá trị quan sát](acceptance-criteria.md#final-remediation--owner-duyệt-2026-12-23).

Lệnh targeted từ `BE/EduMate/EduMate`, với cùng datasource và timezone như full gate.

```powershell
.\gradlew.bat test --tests '*PlanningCommandIntegrationTest.rescheduledHistoricalSessionCreatesIndependentCheckInAndProgress' --tests '*PlanningCommandIntegrationTest.futureRescheduleKeepsLogicalIdentity'
```

### W6 Generate/Apply qua trình duyệt

**PASS**. Trên runtime JAR cuối, route `/planner` gửi POST planning-runs, nhận SSE thật HTTP 200 `text/event-stream` tại run 36, hiển thị Draft 98, Apply và reload đọc Active 98. Tuần fixture `2026-12-28`, viewport 1366 × 900.

```powershell
$env:W6_SSE_FIXTURE_UI = 'http://127.0.0.1:15173'
$env:W6_SSE_FIXTURE_API = 'http://127.0.0.1:18089'
node "$env:TEMP\w78-f02-integrated\w6.cjs"
```

Bằng chứng stdout tại `%TEMP%\w78-f02-integrated\w6-new-final-retry.log`.

### W7 manual editing và W8 progress qua trình duyệt

| Ca | Kết quả | Bằng chứng |
|---|---|---|
| W7 ghim và revision history | PASS | Calendar ghi mutation với key, reload và đọc đúng Active 100. Browser và history API đọc revision gốc 99. Request `55b55f2a-6eac-4eb5-a12d-4bff18d6a865`. |
| W8 ghi và đọc progress | PASS | Plan 29, browser kiểm hoàn thành một chạm, partial, missed, làm rơi phản hồi thật sau commit, retry cùng key và reload tổng kết. Request retry `e5ec6701-3a2a-4af9-bf7d-76ad54fe31fb`. |

```powershell
$env:NODE_PATH = 'D:\CodeLearning\NoteRepo\FE\node_modules'
node "$env:TEMP\w78-f02-integrated\w7-browser.cjs"
node "$env:TEMP\w78-f02-integrated\w8-browser.cjs"
```

Bằng chứng stdout trong `%TEMP%\w78-f02-integrated\w7-new-final.log` và `w8-new-final.log`.

### F03 dời lịch và check-in qua API thật từ trình duyệt

**PASS**. Dùng JAR cuối tại `127.0.0.1:18089`, FE tại `127.0.0.1:15173` và MySQL test riêng. Tạo và Apply qua API. Playwright gửi PATCH thật từ browser context và dùng nút Hoàn thành trên lịch để tạo check-in COMPLETED HTTP 201. Plan 38, run 47, revision 116 → 117, logical ID 267 → 273. Revision 116 vẫn chứa phiên gốc, phiên 273 chuyển từ chưa đủ điều kiện sang đủ điều kiện. PATCH request `2dfac13f-0790-4388-9f78-d108fc92af80`, check-in request `366d4298-3672-4686-a74b-8fa1b1df7ae3`. Tổng kết API có planned 360, actual 30, eligible 2, completed 1, ledgerVersion 1.

```powershell
$env:NODE_PATH = 'D:\CodeLearning\NoteRepo\FE\node_modules'
node "$env:TEMP\w78-f02-integrated\historical-browser-fetch.cjs"
```

**FAIL khi tự động thao tác form dời lịch**. Các lần thử picker chưa cập nhật đúng bằng harness. Lượt PATCH riêng vào thứ Năm nhận 422 DAILY_CAP. Slot thứ Sáu hợp lệ qua PATCH. Lượt cuối gửi PATCH qua fetch trong trình duyệt và trực tiếp thao tác UI cho check-in. Dùng SQL trên fixture cô lập để dựng lịch sử và mô phỏng giờ trôi trước check-in. Test MySQL dùng clock điều khiển để đối chiếu bất biến lịch sử và ranh giới endAt. Bằng chứng stdout tại `%TEMP%\w78-f02-integrated\historical-browser-fetch-final.log`.

### F01 — Backend CI

Kết quả CI, tái hiện MySQL, đối chiếu 15 test từng lỗi và 11 skip được ghi tại [báo cáo F01 W7](../W7-manual-edit/test-plan-report.md#f01--backend-ci-và-môi-trường-mysql).
