# Test Plan / Report · W10

[Index](../W10-explanation.md) · [Plan T01–T12](../../dev-plan/W10-explanation/test-plan-report.md) · [Evidence](evidence.md)

## Test Plan

Kế hoạch và ma trận chấp nhận giữ tại [plan](../../dev-plan/W10-explanation/test-plan-report.md). Ghi kết quả thực tế bên dưới, không coi việc lập kế hoạch là đã chạy.

## Test Report

<a id="archive-w10"></a>
### Kiểm tra sau khi chuyển evidence vào project · 27/12/2026

Từ gốc repo, chạy lệnh sau trên [bản lưu cục bộ](evidence.md#final-393a65a). Script và dữ liệu trong `.tmp/` chỉ có trên máy đã lưu evidence.

```powershell
& 'C:\Users\Admin\.cache\codex-runtimes\codex-primary-runtime\dependencies\python\python.exe' -B -X utf8 .tmp\evidence\W10\verify_archive.py
```

| Kiểm tra | Kết quả | Đối chiếu |
| --- | --- | --- |
| T10 | PASS | 182/182 file khớp cả hai manifest trước và sau kiểm tra. SHA-256 của side-effects và JAR nghiệm thu khớp. Evaluator cho cùng JSON với bản trong Git. Hai chế độ check_history, verify.py và controls.py đều trả exit 0. |
| F07 và T12 | PASS | check_f07.py đối chiếu 102 lượt với XML ba giai đoạn. check_full.py đối chiếu 794 lượt với 790 lượt trước sửa, giữ nguyên 13 SKIPPED. |
| Hợp đồng API | PASS | contracts.cjs kiểm tra parser W9 và ví dụ OpenAPI W10. |
| Chạy lại toàn bộ ứng dụng, Gradle, Vitest và browser | NOT RUN | Phạm vi chỉ gồm di chuyển, dọn và kiểm tra lại evidence đã lưu. |

<a id="final-393a65a"></a>
### Nghiệm thu W10 · 393a65a · 27/12/2026

**READY FOR FINAL REVIEW.** [SHA, R01–R04 và artifact](evidence.md#final-393a65a) · [AC01–AC08](acceptance-criteria.md). Mỗi dòng dùng mẫu số của chính lượt chạy. F07, T10 và T12 có test trùng nhau.

| Gate | Kết quả | Bằng chứng tại `D:/w10-final-393a65a/` |
| --- | --- | --- |
| F07 Phase 1–3 và rollback | PASS | 102 PASS, 0 FAIL, 0 SKIPPED trong 14 XML. `f07/run.log`, `f07/check.log`, `f07/db.tsv`. |
| T10 Java | PASS | 98 PASS, 0 FAIL, 0 SKIPPED trong 17 XML. `t10/run.log`, capture mới ở `t10/final/`. |
| T10 evaluator và đối chứng | PASS | Trong `t10/` có `eval.log`, `verify.log`, `history.log`, `summaries.log`, `controls.log`. 14 nhóm thiếu/hỏng, 7 ca M05–M06 và 11 ca M07–M09 đều cho kết quả dự kiến. |
| T11 | COMPLETED_WITH_LIMITATIONS | [Kết quả owner giữ nguyên](t11/ket-qua.md). Một người nội bộ và một người độc lập. Có 11/20 cặp điểm, độ rõ 39/11 và hữu ích 37/11, không điền ô trống. Chấm lại, bộ B và browser T08 mới đều NOT RUN theo phạm vi. |
| T12 backend | PASS | Exit 0 sau 6m03s. 111 XML, 794 lượt, 781 PASS, 0 FAIL, 13 SKIPPED. `final/run.log`, `final/verification.log`. |
| T12 Checkstyle, PMD, bootJar | PASS | 0 lỗi Checkstyle trên 181 file main và 120 file test. PMD main/test không có vi phạm. Đã tạo `EduMate-0.0.1-SNAPSHOT.jar`. |
| T12 JaCoCo | PASS | `jacocoTestReport` xuất XML và HTML. Dòng 6.885/7.462 (92,27%), nhánh 3.613/4.740 (76,22%), lệnh 38.787/41.594 (93,25%). |
| T12 frontend | PASS | `fe.log` có 333 PASS, 0 FAIL, 0 SKIPPED trong 37 file. Có cảnh báo Vue. `build.log` xác nhận vue-tsc và Vite thành công. |
| T12 Python | PASS | `python.log` có 18 PASS, 0 FAIL, 0 SKIPPED. |

**F07.** Đối chiếu XML theo lớp, tên và số lần thực thi. Đủ 75 lượt [Phase 2](#f07-negative), gồm 22 lượt [Phase 1](#f07-positive), 18 ca rollback qua publish, Apply và Archive and Apply, bốn ca ID mới và NO_CHANGE. Đủ 21 probe [Phase 3](#phase3) gồm 14 ca resolver và 7 ca Apply. Bốn lượt mới trong suite kiểm R03. Hai lượt còn lại là F07NormalConfirmation kế thừa thêm khi đưa lớp probe vào test source set. Tổng 102 lượt gồm cả hai lượt lặp đó.

**T10.** 42 case và 6 nhóm D6 bổ sung, D6 đạt 7/7. Không thiếu artifact, case, kênh đo hoặc cặp đối chiếu. 219 lượt đọc chuẩn gồm 89 gốc và 130 bản sao. M01/M03/M04 đạt 157/157, M02 đạt 134/134, M05 đạt 130/130 và M06 có 0/499 mệnh đề thiếu căn cứ. M07 có 0/46 vi phạm và 0/22 cặp khác biệt. M08 và M09 đều 0/340 GET giải thích và 0/73 GET revision. M10 chỉ báo cáo, 62/85 thiếu, 23/85 có căn cứ, 0/85 khác. Giữ nhãn NOT VERIFIED cố định. [Bảng phân nhóm](#t10-final) khớp toàn bộ [kết quả mới](e30/report.json).

**Lỗi gọi script cục bộ đã xử lý.** Lần đầu `eval.ps1` FAIL (exit 1) vì biểu thức PowerShell sai làm đường dẫn thành `D:/t10/final`. Xem `t10/launcher-error.log`. Chưa đọc capture thật. Đổi biến thư mục thành `$PSScriptRoot` và gọi lại trên chính capture đã tạo. Không sửa evaluator, lock hoặc tiêu chí M01–M10.

**T12 · SKIPPED.** So với 790 lượt tại `bba7c1c`, giữ đủ các ca cũ và thêm bốn lượt R03. Danh sách 13 ca SKIPPED không đổi. Sáu ca thiếu cấu hình provider thật (MultiAgentNativeCanary 1, PlanningNativeToolCanary 3, PlanningProviderCorpus 1, PlanningProvider 1). Sáu ca upgrade W4–W9 cần schema trống riêng, chưa đặt các biến `W4_UPGRADE_DB_URL` đến `W9_UPGRADE_DB_URL`. W9LegacyReplay cần DB trống riêng tại cổng 13337 và `W9_LEGACY_REPLAY=true`. Không tính các ca này là PASS.

**T12 · W6–W9.** PASS trong các ca đã chạy. W6 có PlanningEngineTest 12, PlanningFallbackRegressionTest 4, PlanningWorkerRaceIntegrationTest 45. W7 có ManualIdempotencyIntegrationTest 20. W8 có ProgressCommandIntegrationTest 5. W9 có ReplanApplyIntegrationTest 97, ReplanRunApiIntegrationTest 48 và ArchivePreparationIntegrationTest 5. `contracts.log` xác nhận parser W9 tại `f87c773` đọc DTO có summary, parser hiện tại đọc hai ví dụ 200. Vitest có PlannerFallback 34, WeeklyCalendarPagination 9 và planningApi 37. Rà 22 file service thay đổi từ `f87c773`, gồm diff R03 ở năm file service. Không thấy truy vấn trực tiếp. Hai phương thức đọc theo tập ID thuộc PlanRevisionRepository và PlanSessionRepository.

#### Lệnh nghiệm thu

Các lệnh đã chạy từ gốc repo với JDK 21, nhóm theo công cụ. Đường dẫn ngoài repo dưới đây chỉ ghi nhận vị trí runner, probe và log của lượt này. Khi chạy lại, đặt toàn bộ file mới trong dự án và dùng thư mục capture trống. Các lệnh gate cuối trả exit 0. Lệnh tìm mẫu truy vấn bằng rg trả 1 vì không có kết quả khớp.

```powershell
$w='D:/w10-final-393a65a'
$env:PYTHONUTF8='1'
Push-Location BE/EduMate/EduMate
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$w/portable.ps1" f07
Pop-Location
python "$w/check_f07.py"
Push-Location BE/EduMate/EduMate
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$w/portable.ps1" t10
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$w/eval.ps1"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$w/portable.ps1" final
python "$w/check_full.py"
Pop-Location
node "$w/contracts.cjs"
python -m unittest discover -v -s BE/EduMate/EduMate/src/test/e30
npm.cmd --prefix FE test -- --maxWorkers=2
npm.cmd --prefix FE run build
git diff --exit-code 0aa86f2 HEAD -- BE/EduMate/EduMate/src/main
git diff --exit-code bba7c1c HEAD -- BE/EduMate/EduMate/build.gradle.kts BE/EduMate/EduMate/config BE/EduMate/EduMate/src/test/e30 document/agent-report/dev-note/W10-explanation/e30 FE
git diff f87c773...HEAD -- '*src/main/*/repository/*'
$s=git diff --name-only f87c773...HEAD -- '*src/main/*/service/*'
rg -n -i 'JdbcTemplate|entityManager|JdbcClient|org.hibernate.Session|DataSource|\b(createQuery|createNativeQuery|prepareStatement|@Query)\b|\b(select|insert into|delete from|update [a-z_]+ set)\b' $s
```

Runner dùng cùng cấu hình [Phase 3](#phase3) cho MySQL, JWT tạm, UTC, audit độc quyền ở t10 và final. Init script chỉ đổi buildDir, riêng f07 thêm hai probe gốc. T10 giữ nguyên lệnh init trước Gradle, bộ lọc, evaluator và các đối chứng của Phase 3 với `$e="$w/t10"`. Ba lệnh Gradle tương ứng với f07, t10 và final. Trong runner, `$w` là thư mục con của từng lượt.

```powershell
$gradle=@('--max-workers=2','--project-cache-dir',"$w/cache",'--init-script',"$w/init.gradle",'--console=plain','--no-daemon')
./gradlew.bat @gradle test --tests '*F07ClosureProbe.live*' --tests '*ReplanApplyIntegrationTest.f07Negative*' --tests '*ReplanPublishDecisionTest' --tests '*ReplanApplyIntegrationTest.f07*' --tests '*ReplanApplyIntegrationTest.commitAfterWeekEnd*' --tests '*ReplanApplyIntegrationTest.changedProtected*' --tests '*ReplanApplyIntegrationTest.applyAcknowledges*' --tests '*ReplanApplyIntegrationTest.missedLedger*' --tests '*PlanningWorkerRaceIntegrationTest.replanNoChange*' --tests '*PlanningWorkerRaceIntegrationTest.persistedReplanDiff*' --tests '*PlanningWorkerRaceIntegrationTest.exactEditableAuditOrigin*' --tests '*PlanningWorkerRaceIntegrationTest.replanRejectsDestructive*' --tests '*PlanningWorkerRaceIntegrationTest*F07NormalConfirmation*' --tests '*ReplanIdentityTest' --tests '*ReplanApplyOriginNoChangeTest' --tests '*OverrideOriginTest' --tests '*ReplanBusyOverrideTest' --tests '*ArchivePreparationIntegrationTest'
./gradlew.bat @gradle test --tests '*E30*Test' --tests '*WeeklyStrategyRendererTest' --tests '*ReasonFactsReaderTest' --tests '*ReasonFactsWriterTest' --tests '*PlanningWorkerRaceIntegrationTest.exactEditableAuditOriginSurvivesTwoReplansAndApplies' --tests '*PlanningWorkerRaceIntegrationTest*F07NormalConfirmation*' --tests '*ArchivePreparationIntegrationTest.preparesAllWeeksAndAppliesAtomicallyWithReplay' --tests '*W10ReadSideEffectIntegrationTest'
./gradlew.bat @gradle clean check bootJar --continue
```

<a id="phase3"></a>
### Lịch sử Phase 3/3 · Trước khi sửa R03 và R04 tại bba7c1c · 27/12/2026

**W10 BLOCKED.** [F07 R03](evidence.md#f07-r03) làm [AC02 và AC03](acceptance-criteria.md#f07) FAIL. [Gate T12](evidence.md#phase3-gates) cũng FAIL. Các lượt dưới đây dùng bộ test và số đếm riêng, không cộng dồn. Thư mục cục bộ `D:/w10-p3-bba7c1c/`.

| Kiểm tra | Kết quả | Bằng chứng |
| --- | --- | --- |
| [Phase 1](#f07-positive) và [Phase 2](#f07-negative) | PASS | `phase1.log` xác nhận 189 dòng, 18 tổ hợp, 22 lượt. `history.log` đối chiếu XML theo lớp, tên và số lần chạy. Đủ 22 lượt Phase 1 và 26 lượt baseline trong 75/75 green2. Cả 75 đều PASS ở từng gate đầy đủ bên dưới, gồm các ca R01–R02. |
| F07 bổ sung ngoài suite | **FAIL** | `f07/run.log`, exit 1, 20 PASS, 1 FAIL, 0 skip. MySQL cổng 57320. Resolver 14/14. Apply 6/7, chỉ NEW_ID FAIL. [Dữ liệu và cách tái hiện](evidence.md#f07-r03). |
| Backend clean check bootJar, lượt final | **FAIL** | `final/run.log`, cổng 52409, exit 1 sau 5m10s. 111 XML, 790 lượt, 776 PASS, 1 FAIL, 13 skipped. Test watchdog kế thừa ở ReplanApplyIntegrationTest. |
| Backend clean check bootJar, lượt recheck | **FAIL** | `recheck/run.log`, cổng 50068, exit 1 sau 7m30s. 111 XML, 790 lượt, 775 PASS, 2 FAIL, 13 skipped. Cùng phương thức watchdogExpiresAnotherRunWhileWorkerIsBlocked ở PlanningWorkerRaceIntegrationTest và ReplanRunApiIntegrationTest. Cả ba lỗi qua hai lượt đều tại PlanningWorkerRaceIntegrationTest.java:178 khi thiết lập mock. |
| Checkstyle, PMD, bootJar | PASS | Cả hai lượt, Checkstyle 181 file main và 120 file test, PMD main/test không vi phạm. JAR tại `build/libs/` của mỗi lượt. Gradle chạy với --continue. |
| jacocoTestReport | NOT RUN | Gradle không chạy task này vì test thất bại. Không báo coverage mới. |
| Frontend test và build | PASS | Exit 0 từng lệnh. `fe.log` có 333/333, 37 file, 0 skip, có cảnh báo Vue. `build.log` có vue-tsc và Vite thành công. |
| Python evaluator | PASS | `python.log`, exit 0, 18/18, 0 skip. |
| T10 mới | PASS | `t10/run.log`, exit 0, 98 lượt Java trong 17 XML, 0 skip. [Bằng chứng và lý do chạy lại](evidence.md#phase3-gates). |
| T08 mới, T11 và bộ B | NOT RUN | FE không đổi từ `b1ae7e0`. Giữ phạm vi T08 ngày 25/12. [T11 COMPLETED_WITH_LIMITATIONS](t11/ket-qua.md) và điểm M11 giữ nguyên. |

**T10.** 42 case và 6 nhóm D6 bổ sung, không thiếu artifact. M01/M03/M04 đạt 157/157, M02 đạt 134/134, M05 đạt 130/130, M06 có 0/499 mệnh đề thiếu căn cứ. M07 có 0/46 vi phạm và 0/22 cặp khác biệt. M08–M09 đều bằng 0 trên 340 GET giải thích và 73 GET revision. Có 219 lượt đọc chuẩn. D6 đạt 7/7. M10 chỉ báo cáo, 62/85 thiếu, 23/85 có căn cứ, 0 lỗi khác. Nhãn NOT VERIFIED cố định của M10 giữ nguyên. [Bảng theo nhóm](#t10-final) và [JSON theo case](e30/report.json) khớp lần chạy mới. Đối chứng PASS gồm 14 ca xóa và làm sai, 7 ca M05–M06 và 11 ca M07–M09. Các kết quả FAIL hoặc NOT VERIFIED được tiêm có chủ đích chỉ tính trong đối chứng.

**Hồi quy W6–W9 theo lượt recheck.** `recheck/count.log` so với 750 lượt tại `b94c32b` có thêm 40, không mất tên hoặc thay đổi danh sách skip.

| Phạm vi | Kết quả |
| --- | --- |
| W6 | PASS cho verifier, cờ tin cậy, fallback và rescue. PlanningEngineTest 12, PlanningEngineTrustedFlagsTest 4, PlanningFallbackRegressionTest 4, E30StrategyMatrixIntegrationTest 22. **FAIL** test watchdog. |
| W7 | PASS cho ManualIdempotencyIntegrationTest 20, ManualSessionRulesTest 2, OverrideOriginTest 3 và xác nhận ghim/bỏ ghim. **FAIL** khi dùng lại quyền BUSY của W7 trên ID mới tại Apply W9, xem R03. |
| W8 | PASS trong ca chạy. ProgressCommandIntegrationTest 5, WeeklyProgressFactsTest 2, checkInAndApplySerializeInBothLockOrders và missedLedgerSurvivesReplanAndReplacementCanBeCheckedInBeforeClose. |
| W9 | **FAIL** R03. Trong suite, ReplanApplyIntegrationTest 94/94, ReplanRunApiIntegrationTest 47/48 do watchdog, ArchivePreparationIntegrationTest 5/5 và ArchiveReceiptFaultIntegrationTest 1/1. PASS router, PlannerFallback 34, WeeklyCalendarPagination 9 và planningApi 37. `contracts.log` xác nhận parser W9 tại `f87c773` nhận DTO có summary và parser `bba7c1c` nhận hai ví dụ 200 W10. |
| Kiến trúc | PASS. Rà diff so với `f87c773`, không thấy service tự truy vấn trong 22 file thay đổi. Hai phương thức đọc theo tập ID ở PlanRevisionRepository và PlanSessionRepository. |

**13 skipped · NOT RUN ở mỗi lượt đầy đủ.** Có 6 ca cần provider thật chưa cấu hình gồm MultiAgentNativeCanaryTest 1, PlanningNativeToolCanaryTest 3, PlanningProviderCorpusTest 1, PlanningProviderTest 1. Có 6 ca cần schema nâng cấp trống riêng, không đặt W4_UPGRADE_DB_URL đến W9_UPGRADE_DB_URL cho Task, Planning, PlanningRun, ManualSession, Progress và W9FlywayUpgrade. Một W9LegacyReplayIntegrationTest không bật W9_LEGACY_REPLAY, yêu cầu DB riêng tại 13337. Xem từng tên trong `final/count.log` và `recheck/count.log`.

**Lượt Docker không dùng để tính kết quả.** Thử khởi động ban đầu bị ngắt khi chờ MySQL. Lượt `gate/gate.log` cổng 65264 bị dừng khi worker chờ đọc socket MySQL và Docker trả 500. Gradle FAIL do worker bị dừng. `f07/probe.log` gặp Docker 500 trước Gradle, test NOT RUN. Chuyển sang MySQL 8.4.13 cục bộ, mỗi lượt một server mới trên loopback, schema app_test, UTC, performance_schema bật. Các server thử nghiệm đã dừng. Không sửa suite, production hoặc giới hạn chất lượng.

#### Lệnh đã chạy

Từ gốc repo, JDK 21. Script, log và mã probe chỉ lưu cục bộ. Lệnh rg trả exit 1 vì không có kết quả khớp. Hai lệnh đầu trong thư mục backend bên dưới là các lượt Docker gặp lỗi. Runner portable tạo thông tin xác thực tạm, đặt DB_URL, DB_USERNAME, DB_PASSWORD, JWT_SECRET_BASE64, bật W10_READ_AUDIT, W10_READ_AUDIT_EXCLUSIVE và ghép URL/UUID riêng cho final, recheck và t10. Chỉ t10 đặt E30_CAPTURE, khởi tạo lock trước Gradle. Chỉ f07 thêm `f07/src` vào test source set bằng init.gradle.

```powershell
$root='D:/w10-p3-bba7c1c'
$e="$root/t10"
$env:PYTHONUTF8=1
python D:/w10-f07-p1-a7f705b/review.py
python -m unittest discover -v -s BE/EduMate/EduMate/src/test/e30
npm.cmd --prefix FE test -- --maxWorkers=2
npm.cmd --prefix FE run build
node "$root/contracts.cjs"
git diff --exit-code b1ae7e0 HEAD -- FE
git diff 5a5c761..HEAD --stat -- BE/EduMate/EduMate/src/main BE/EduMate/EduMate/src/test/e30 FE
git diff origin/main...HEAD -- '*src/main/*/repository/*'
$s=git diff --name-only origin/main...HEAD -- '*src/main/*/service/*'
rg -n -i 'JdbcTemplate|entityManager|JdbcClient|org.hibernate.Session|DataSource|\b(createQuery|createNativeQuery|prepareStatement|@Query)\b|\b(select|insert into|delete from|update [a-z_]+ set)\b' $s
Push-Location BE/EduMate/EduMate
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$root/gate/gate.ps1"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$root/f07/run.ps1"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$root/portable.ps1" final
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$root/portable.ps1" f07
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$root/portable.ps1" recheck
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$root/portable.ps1" t10
Pop-Location
python "$root/history.py"
python "$root/count.py" "$root/final/build/test-results/test"
python "$root/count.py" "$root/recheck/build/test-results/test"
Get-ChildItem "$root/recheck/build/libs" | Get-FileHash
```

Trong portable.ps1, `$w` là thư mục của từng lượt. Hai gate chạy lệnh đầu, probe chạy lệnh thứ hai, T10 chạy hai lệnh cuối.

```powershell
$env:JAVA_TOOL_OPTIONS='-Duser.timezone=UTC -XX:TieredStopAtLevel=1'
$gradle=@('--max-workers=2','--project-cache-dir',"$w/cache",'--init-script',"$w/init.gradle",'--console=plain','--no-daemon')
./gradlew.bat @gradle clean check bootJar --continue
./gradlew.bat @gradle test --tests '*F07ClosureProbe.live*'
python src/test/e30/evaluate.py init $env:E30_CAPTURE
./gradlew.bat @gradle test --tests '*E30*Test' --tests '*WeeklyStrategyRendererTest' --tests '*ReasonFactsReaderTest' --tests '*ReasonFactsWriterTest' --tests '*PlanningWorkerRaceIntegrationTest.exactEditableAuditOriginSurvivesTwoReplansAndApplies' --tests '*PlanningWorkerRaceIntegrationTest*F07NormalConfirmation*' --tests '*ArchivePreparationIntegrationTest.preparesAllWeeksAndAppliesAtomicallyWithReplay' --tests '*W10ReadSideEffectIntegrationTest'
```

Đối chứng T10 từ backend. Dùng thư mục mới cho lượt capture khác để không ghi đè bằng chứng. `baseline.json` là bản sao report trong repo. `verify.py` dùng lock cũ chỉ để đối chiếu.

```powershell
$env:E30_CAPTURE="$e/final"
Get-ChildItem "$e/final" -File | Get-FileHash | ForEach-Object {"$($_.Hash)  $([IO.Path]::GetFileName($_.Path))"} | Set-Content "$e/before.sha256" -Encoding ascii
python -X utf8 src/test/e30/evaluate.py evaluate $env:E30_CAPTURE | Set-Content -Encoding utf8 "$e/report.json"
python "$e/verify.py"
python src/test/e30/check_history.py $env:E30_CAPTURE --summaries
python src/test/e30/check_history.py $env:E30_CAPTURE --case-summaries
python D:/e30t06/controls.py $env:E30_CAPTURE
Get-ChildItem "$e/final" -File | Get-FileHash | ForEach-Object {"$($_.Hash)  $([IO.Path]::GetFileName($_.Path))"} | Set-Content "$e/after.sha256" -Encoding ascii
if(Compare-Object (Get-Content "$e/before.sha256") (Get-Content "$e/after.sha256")){throw 'capture changed'}
Get-FileHash "$e/final/side-effects.jsonl" | Format-List
python -c "import sys,json,pathlib; a,b,c,d=[pathlib.Path(f).read_text(encoding='utf-8-sig') for f in sys.argv[1:]];assert json.loads(a)==json.loads(b);assert c==d;print('PASS report, normalized lock')" "$e/report.json" "$e/baseline.json" "$e/final/corpus-lock.json" "../../../document/agent-report/dev-note/W10-explanation/e30/corpus-lock.json"
```

<a id="f07-negative"></a>
### T03–T04 · F07 · Phase 2/3 · 27/12/2026

Baseline production `0097a96`. Xem [đối chiếu R01–R02 và DB](evidence.md#f07-phase2) cùng [giới hạn AC02–AC03](acceptance-criteria.md#f07). Kiểm giao dịch Spring trên MySQL 8.4.9 riêng từng lượt, schema `app_test`, JDK 21 UTC. Các ca âm sửa dữ liệu trực tiếp ngoài giao dịch đang thử. Không gọi provider ngoài.

| Lượt | Kết quả | Bằng chứng cục bộ dưới `D:/w10-f07-p2-0097a96/` |
| --- | --- | --- |
| baseline1 | **FAIL** 23/26 đạt | `baseline1-xml/`, `baseline1.tsv`. NEW_RAW và NEW_DIRECT ghi thành công sai thiết kế. R02 nhận NO_CHANGE thay vì CHANGED ở ca hộp trắng. |
| green1 | **FAIL** 73/75 đạt | `green1-xml/`. Hai lượt F07NormalConfirmation kế thừa từ lớp cha dừng trước assertion vì Spring không tìm được bean override auditReads. Checkstyle và PMD main/test PASS. |
| green2 | **PASS** 75/75 | `green2.log`, `green2-xml/`, `green2.tsv`, `green2-r01-state.tsv`. Chuyển khai báo spy lên PlanningWorkerRaceIntegrationTest, giữ oracle và bộ lọc. Exit 0, 11 XML, 0 lỗi, 0 skip. Đủ cả 26 lượt baseline. |
| Checkstyle và PMD toàn backend | **PASS** | `build/reports/checkstyle/{main,test}.xml` kiểm 181 và 120 file. `build/reports/pmd/{main,test}.xml` không vi phạm. Lượt cuối chạy lại hai task test, hai task main UP-TO-DATE từ green1. |
| T12 toàn bộ, E30, frontend, browser và T11 | **NOT RUN** | Ngoài Phase 2. [T12 tại b94c32b](#t12-final) có trước thay đổi runtime. |

**Kết quả theo đường ghi ở green2.** Cả 18 ca dưới đây đều PASS. Các mã 409 được kiểm trên AppException của service. Ngoại lệ trong bảng là kết quả ở biên giao dịch, không suy ra mã HTTP.

| Lỗi | Publish sau capture | Apply REPLAN | Archive and Apply |
| --- | --- | --- | --- |
| Xóa raw hoặc thay audit cùng tuple (2 ca) | Replan base changed | 409 STALE_PLAN | 409 ARCHIVE_IMPACT_STALE |
| Audit thừa | Copy has direct audit | Copy has direct audit | Copy has direct audit |
| Tự trỏ hoặc qua trung gian (2 ca) | Missing override origin audit | 409 STALE_PLAN | Missing override origin audit |
| Lỗi đọc audit | DataAccessResourceFailureException | DataAccessResourceFailureException | DataAccessResourceFailureException |

- **PASS 23 lượt tích hợp âm và no-op** gồm 18 lượt trên, 4 ca ID mới tại Apply và 1 test kiểm cả publish SUCCEEDED/NO_CHANGE không tạo nháp lẫn Apply 409 NO_CHANGE. Mỗi lệnh bị từ chối đều kiểm trạng thái trước và sau.
- **PASS 22 lượt đường hợp lệ** gồm 16 tổ hợp f07OverrideHistory và 2 ca F07NormalConfirmation chạy ở 3 lớp. Có 18 tổ hợp riêng như [Phase 1](#f07-positive).
- **PASS 30 lượt còn lại** gồm ReplanPublishDecisionTest 3, ReplanIdentityTest 4, OverrideOriginTest 3, ReplanApplyOriginNoChangeTest 1, ReplanBusyOverrideTest 1, ArchivePreparationIntegrationTest 5, PlanningWorkerRaceIntegrationTest 9 và 4 lượt hồi quy khác của ReplanApplyIntegrationTest.

**Lệnh từ gốc repo.** Các runner cục bộ khởi tạo và dừng MySQL, đặt DB_URL, thông tin xác thực tạm và `JAVA_TOOL_OPTIONS=-Duser.timezone=UTC -XX:TieredStopAtLevel=1`. Init script chuyển buildDir ra `$w/build`.

```powershell
$w='D:/w10-f07-p2-0097a96'
Push-Location BE/EduMate/EduMate
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$w/run.ps1" baseline1 *> "$w/baseline1.log"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$w/verify.ps1" green1 *> "$w/green1.log"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$w/verify.ps1" green2 *> "$w/green2.log"
Pop-Location
```

**Lệnh Gradle trong các runner** tại `BE/EduMate/EduMate`. Lệnh đầu chạy trước sửa production. Hai lượt sau cùng dùng lệnh cuối với toàn bộ bộ lọc sau khi bổ sung.

```powershell
$tests=@('test','--tests','*ReplanApplyIntegrationTest.f07Negative*','--tests','*ReplanPublishDecisionTest')
./gradlew.bat --max-workers=2 --project-cache-dir $w/cache --init-script $w/init.gradle --console=plain --init-script $w/focus.gradle @tests
$tests+=@(
  '--tests','*ReplanApplyIntegrationTest.f07*',
  '--tests','*ReplanApplyIntegrationTest.commitAfterWeekEnd*',
  '--tests','*ReplanApplyIntegrationTest.changedProtected*',
  '--tests','*ReplanApplyIntegrationTest.applyAcknowledges*',
  '--tests','*ReplanApplyIntegrationTest.missedLedger*',
  '--tests','*PlanningWorkerRaceIntegrationTest.replanNoChange*',
  '--tests','*PlanningWorkerRaceIntegrationTest.persistedReplanDiff*',
  '--tests','*PlanningWorkerRaceIntegrationTest.exactEditableAuditOrigin*',
  '--tests','*PlanningWorkerRaceIntegrationTest.replanRejectsDestructive*',
  '--tests','*PlanningWorkerRaceIntegrationTest*F07NormalConfirmation*',
  '--tests','*ReplanIdentityTest','--tests','*ReplanApplyOriginNoChangeTest',
  '--tests','*OverrideOriginTest','--tests','*ReplanBusyOverrideTest',
  '--tests','*ArchivePreparationIntegrationTest',
  'checkstyleMain','checkstyleTest','pmdMain','pmdTest','--continue'
)
./gradlew.bat --max-workers=2 --project-cache-dir $w/cache --init-script $w/init.gradle --console=plain --no-daemon @tests
```

<a id="f07-positive"></a>
### T03–T04 · F07 · Phase 1/3 · 27/12/2026

Baseline `a7f705b`, [W10-C01 APPROVED A](minor-adr.md). [Ma trận và mã test](evidence.md) theo [D2.1](../../dev-plan/W10-explanation/detail-design.md). Chỉ thay test và dev-note.

| Kiểm tra | Kết quả | Bằng chứng |
| --- | --- | --- |
| B ghim, protected | PASS | 3 nguồn × 3 cách sao đầu tiên. Sau xác nhận B, đưa đồng hồ đến startAt + 1 giây trước capture. Kiểm protected, preservedOverrideOrigins, candidate từ PlanningEngine.generate và verifier. Một audit trực tiếp tại B. |
| C bỏ ghim, exact editable | PASS | Cùng 9 tổ hợp. PATCH ghim và bỏ ghim đều qua 409 → xác nhận → 200. Hai allocation và hai audit riêng. Candidate khớp exact qua fixture provider và verifier thật. Bản sao giữ audit C. |
| Publish NO_CHANGE | PASS | 6 tổ hợp có lần sao đầu qua REPLAN. Trước vòng thay đổi, gửi nguyên các slot của base có audit trực tiếp, raw null. Không tạo revision hay draft, không đổi active hoặc audit. |
| Checkstyle và PMD | PASS | Chỉ bốn file Java thay đổi. Xem `build/reports/{checkstyle,pmd}/test.xml`. |
| Ca âm và rollback bổ sung, full gate, E30, T11 | NOT RUN | Ngoài Phase 1. AC02–AC03 vẫn PENDING. |

**Chuỗi kiểm chứng.** AI và RULE_BASED là provenance do fixture truyền vào worker khi GENERATE → Apply. MANUAL mô phỏng lịch cũ bằng `MANUAL_EDIT` trên phiên đích và JSON null trên phiên đối chứng sau Apply. Không gieo audit. Tại B hoặc C, raw null và effective bằng ID allocation vừa xác nhận. Lần sao đầu qua REPLAN, thêm tay phiên khác hoặc Archive trực tiếp môn khác đã có trong lịch. Nhánh thêm tay cũng Archive môn vừa thêm trước REPLAN. Mỗi vòng tăng nhu cầu 60 phút để thay đổi phần editable. Cả hai vòng kiểm capture, verifier, publish và Apply. Sau đó thêm tay phiên của môn khác, chuẩn bị nháp, Archive and Apply rồi sửa một phiên khác để kiểm lại audit. Mọi bản sao giữ raw = effective = B.id hoặc C.id, đúng audit ID, source, reasonFacts và tuple. Phiên đối chứng giữ raw và effective null. Đọc lại các revision và so status, text, factors với bản gốc.

**Lệnh chạy từ gốc repo.** JDK 21 UTC, MySQL 8.4.9 riêng, schema `app_test`. Runner tạo và dừng container sau mỗi lượt. `init.gradle` tách buildDir, `focus.gradle` giới hạn kiểm tra tĩnh. Không đặt E30_CAPTURE hay W10_READ_AUDIT.

```powershell
$w='D:/w10-f07-p1-a7f705b'
Push-Location BE/EduMate/EduMate
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$w/focused.ps1" *> "$w/first.log"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$w/verify.ps1" *> "$w/second.log"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$w/final.ps1" *> "$w/final.log"
python "$w/review.py"
Pop-Location
```

Hai runner `verify.ps1` và `final.ps1` chạy cùng lệnh Gradle trong `BE/EduMate/EduMate`.

```powershell
./gradlew.bat --max-workers=2 --project-cache-dir $w/cache --init-script $w/init.gradle --console=plain --no-daemon --init-script $w/focus.gradle checkstyleTest pmdTest --continue test --tests '*PlanningWorkerRaceIntegrationTest*F07NormalConfirmation*' --tests '*ReplanApplyIntegrationTest.f07OverrideHistory'
```

- **Lượt 1 FAIL** · Chỉ chạy test với hai bộ lọc trên, 11/22 lỗi. Ghim phiên cuối khiến phiên trước kết thúc, không còn được tính vào nhu cầu 120 phút. Verifier báo PRIORITY_BELOW_FALLBACK, Archive báo PLAN_INVALID. Chuyển sang ghim phiên đầu khi cả hai còn ở tương lai. Xem `first-xml/`.
- **Lượt 2 FAIL** · Integration PASS 22/22, Checkstyle PASS, PMD FAIL một AvoidDuplicateLiterals. Xem `second-xml/` và `second-pmd.xml`. Dùng lại hằng RULE_BASED. Lượt cuối giữ generator thật cho protected và fixture exact cho editable.
- **Lượt cuối PASS** · Exit 0 tại cổng 55892. Bốn XML trong `build/test-results/test` ghi 22/22 đạt, 0 bỏ qua. Có 16 ca mới và 2 ca cũ chạy ở ba lớp, tổng cộng 18 tổ hợp riêng. Không cộng lượt kế thừa vào độ phủ.
- **Đối chiếu DB PASS** · `review.py` đọc XML, `history.tsv` (189 dòng phiên đích) và `runs.tsv` xuất trước khi dừng MySQL. Tính cả lượt kế thừa có 22 GENERATE, 44 REPLAN CHANGED và 10 NO_CHANGE, tất cả SUCCEEDED. Ví dụ MANUAL legacy, owner giả lập 18, B allocation 494 có audit 26, C allocation 497 có audit 27. Từ C raw null → effective 497, các allocation 498 (Archive), 500 và 503 (REPLAN), 507 (thêm tay), 512 (Archive), 516 (sửa phiên khác) đều giữ raw = effective = 497, audit 27, `MANUAL_EDIT` và tổng 2 audit.

<a id="t12-final"></a>
### T12 · Gate trước Phase 2 và hồi quy W6–W9 · 27/12/2026

Mốc đầu `5a5c761`, mã đã kiểm tại `b94c32b`. Chỉ sửa import, độ dài dòng, hằng lặp và tách nhánh trong 5 file test để gỡ lỗi Checkstyle và PMD. Giữ nguyên oracle, assertion, endpoint, cấu hình chất lượng và mã ứng dụng. Artifact cục bộ tại `D:/w10-closure-5a5c761/`.

| Kiểm tra | Kết quả | Bằng chứng |
| --- | --- | --- |
| Backend clean check bootJar | PASS | Exit 0 sau 7m29s. 111 XML, 750 lượt gồm 737 đạt, 13 bỏ qua, 0 lỗi. Checkstyle và PMD main/test đều 0 vi phạm. JaCoCo report và JAR tạo thành công. Xem `final/gate.log`, `final/count.log`, `final/build/reports/` và `final/build/libs/`. |
| Python evaluator | PASS | 18/18, `python.log` |
| Frontend test | PASS | 333/333 trong 37 file, `fe.log`. Có cảnh báo Vue trong test. |
| Frontend build | PASS | vue-tsc và Vite, `build.log` |
| Hợp đồng W9/W10 | PASS | `contracts.log`. Dùng TypeScript của FE nạp planningApi tại `f87c773` và `5a5c761` với HTTP giả lập. Parser W9 đọc revision có weeklyStrategySummary. Parser hiện tại nhận đúng status và text từ hai ví dụ 200 của openapi/w10.json. |
| Kiến trúc | PASS | Rà diff từ main `f87c773`. Hai phương thức đọc theo tập ID khai báo ở PlanRevisionRepository và PlanSessionRepository. Không thấy truy vấn trực tiếp trong 21 file service thay đổi. |
| Capture T10 mới, browser T08 mới, T11 | NOT RUN | Dùng lại [bằng chứng còn áp dụng](evidence.md). Không cộng số liệu giữa các lượt. |

**Lệnh từ gốc repo.** Các lệnh Python, frontend và probe hợp đồng trả exit 0. Runner dựa trên T10, không đặt E30_CAPTURE. JDK 21 UTC, MySQL 8.4.9 riêng tại `127.0.0.1:58042/app_test`, performance_schema bật. W10_READ_AUDIT và W10_READ_AUDIT_EXCLUSIVE bật với URL và UUID của server riêng, general log ban đầu tắt và trống. Init script chỉ đổi buildDir. Script, log và XML nằm cục bộ.

```powershell
$root='D:/w10-closure-5a5c761'
$env:PYTHONUTF8=1
python -m unittest discover -v -s BE/EduMate/EduMate/src/test/e30
npm.cmd --prefix FE test -- --maxWorkers=2
npm.cmd --prefix FE run build
node "$root/contracts.cjs"
git diff --exit-code 086c6b0 HEAD -- BE/EduMate/EduMate/src/main FE
git diff --exit-code b1ae7e0 HEAD -- FE
git diff origin/main...HEAD -- '*src/main/*/service/*' '*src/main/*/repository/*'
Push-Location BE/EduMate/EduMate
$w="$root/final"
powershell -NoProfile -ExecutionPolicy Bypass -File "$w/gate.ps1"
# Lệnh bên trong runner, sau khi thiết lập MySQL và JWT thử nghiệm
# ./gradlew.bat --max-workers=2 --project-cache-dir $w/cache --init-script $w/init.gradle --console=plain --no-daemon clean check bootJar --continue
Pop-Location
python "$root/count.py" "$w/build/test-results/test"
Get-ChildItem "$w/build/libs" | Get-FileHash
```

**Hồi quy W6–W9 PASS trong các ca chạy.** Không phát hiện regression. JAR SHA-256 `3F74CF688C1957761F384496FF41466239BBE106CD2C70F47ED3199309151891`. Runner đã dừng MySQL riêng. Các số sau là lượt test, kể cả kế thừa.

| Phạm vi | Đối chiếu trong XML và Vitest |
| --- | --- |
| W6 | PlanningEngineTest 12, PlanningEngineTrustedFlagsTest 4, PlanningFallbackRegressionTest 4. Có fallback và rescue trong 22 lượt E30StrategyMatrixIntegrationTest. |
| W7 | ManualIdempotencyIntegrationTest 20, OverrideOriginTest 3, F07NormalConfirmation 6 lượt cho 2 test. [Giới hạn AC02–AC03](acceptance-criteria.md#f07) tại mốc này được kiểm bổ sung ở Phase 1 và 2. |
| W8 | ProgressCommandIntegrationTest 5, WeeklyProgressFactsTest 2, check-in và ledger trong ReplanApplyIntegrationTest. |
| W9 | ReplanApplyIntegrationTest 55, ReplanRunApiIntegrationTest 48, ArchivePreparationIntegrationTest 5 và ArchiveReceiptFaultIntegrationTest 1. Frontend có router, PlannerFallback 34, WeeklyCalendarPagination 9 và parser cũ. |

**Đối chiếu discovery.** Dùng 106 XML còn đủ của mốc 691 tại `D:/w10-m06-build/test-results/test`. Mốc 692 không còn đủ XML để so từng tên. Thêm 66 tên, 7 tên cũ đổi do tham số hóa reader và writer DST, PARTIAL/FALLBACK theo hai offset và ba lượt kế thừa T04 nay chạy từng loại MIXED/V1/LEGACY. Không phát hiện mất kịch bản hoặc skip mới. W10ReadSideEffectIntegrationTest trước skip nay PASS.

**NOT RUN · 13 lượt skip.** Sáu lượt cần provider thật chưa cấu hình (1 MultiAgentNativeCanary, 3 PlanningNativeToolCanary, 1 PlanningProviderCorpus và 1 spike). Sáu lượt cần schema nâng cấp trống riêng (Task, Planning, PlanningRun, ManualSession, Progress và W9FlywayUpgrade). Một W9LegacyReplay yêu cầu bật riêng trên cổng cố định 13337 đã có server khác. Giữ bằng chứng migration ngày 25/12, không tính lại các lượt skip là PASS.

**Lượt đầu FAIL.** Cùng lệnh với `$w=$root`, MySQL cổng 52998. Runner kế thừa performance_schema=OFF từ T10 khiến ba test Archive không quan sát được data_lock_waits. Dừng worker sau 5 lượt, 3 lỗi. PMD còn báo độ phức tạp 10 ở editHistory. Đã chuyển nhóm T04 về cùng nhánh lịch sử trước khi biên dịch test cuối. Xem `gate.log`, `build/reports/pmd/test.xml`. Probe hợp đồng đầu cũng FAIL do kỳ vọng client trả nguyên DTO. Đã đối chiếu parseExplanation và sửa kỳ vọng về đúng hai trường client trả sau xác thực, xem `contracts-first.log`. Không đổi API.

<a id="t10-final"></a>
### T10 · Capture E30 trước Phase 2 · 27/12/2026

**T10 PASS trên corpus đã khóa.** [Kết quả evaluator](e30/report.json) ghi M01–M09 PASS trong cùng một lượt. [Lock](e30/corpus-lock.json) có 42 case và 6 nhóm D6 bổ sung. Không thiếu, loại hay ghép artifact. `coverageGaps` rỗng, không có case chưa đủ mẫu bắt buộc, request hoặc cặp so sánh bị thiếu, kênh chưa đo hay lỗi binding. 219 khóa owner/plan/revision/logical khác nhau gồm 89 quyết định gốc và 130 bản sao. Các lượt lặp, đối chứng âm và tuần trống không làm tăng S.

| Chỉ số | Kết quả | Đối chiếu |
| --- | --- | --- |
| M01 | PASS 157/157 | Mọi câu GROUNDED khớp căn cứ và oracle của fixture. |
| M02 | PASS 134/134 | 74 gốc mới và 60 bản sao. Cả 74/74 quyết định mới đạt ở mọi lượt đã khai báo. |
| M03 | PASS 157/157 | 20–60 từ mỗi lời giải thích. |
| M04 | PASS 157/157 | 1–2 câu hoàn chỉnh mỗi lời giải thích. |
| M05 | PASS 130/130 | Khớp gốc và bản sao. 27/27 case có cặp cũng khớp summary đọc lại cùng revision. |
| M06 | PASS 0/499 thiếu căn cứ | Evaluator ghi 499/499 mệnh đề được chứng minh, gồm cả summary. |
| M07 | PASS 0/46 | 27 GET giải thích, 19 GET revision thuộc ma trận âm. 0/22 cặp lộ khác biệt về status, code hoặc body sau chuẩn hóa requestId (13 và 9 cặp). |
| M08 | PASS 0/340 và 0/73 | GET giải thích và GET revision. Tổng và max từng kênh provider, strategy và HTTP tới provider loopback đều 0. |
| M09 | PASS 0/340 và 0/73 | Cùng hai nhóm. Tổng và max SQL ghi, ghi entity qua Hibernate và thay đổi fingerprint đều 0. Không thấy flush. |
| M10 | Chỉ báo cáo | 62/85 L trả INSUFFICIENT_EVIDENCE, 23/85 GROUNDED hợp lệ, 0/85 khác. |
| M11 | Chỉ báo cáo | [T11 và điểm từng nhóm](t11/ket-qua.md) giữ **COMPLETED_WITH_LIMITATIONS** theo owner. Hai phiếu, một người độc lập. Độ rõ 39/11, hữu ích 37/11. Bộ B **NOT RUN**. |

**M10 và nhãn NOT VERIFIED.** [Evaluator](../../../../BE/EduMate/EduMate/src/test/e30/evaluate.py#L412) gán cố định nhãn này cho M10. Giữ nguyên JSON. Đối chiếu từng slot L với manifest cho đủ 15 gốc và 70 bản sao. Không có mẫu L thiếu kết quả và không có metric bắt buộc nào còn NOT VERIFIED. Theo [rubric](../../dev-plan/W10-explanation/test-plan-report.md), M10 không có ngưỡng PASS/FAIL. Không cần thêm fixture để giải thích nhãn này.

- Một lần sao mỗi gốc LEGACY-NULL, INCOMPLETE, MISMATCH cho 2 lượt thiếu mỗi loại. VALID cho 2 lượt có căn cứ.
- Sáu lần sao mỗi gốc T04. Hai chuỗi LEGACY và MIXED có tổng cộng 14 lượt thiếu mỗi loại null, malformed, MANUAL_EDIT, PRESERVED_PIN. Có 14 lượt valid và 7 lượt editable có căn cứ. Tách theo chuỗi lần lượt là 28 thiếu và 14 có căn cứ trên 42 L, 28 thiếu và 7 có căn cứ trên 35 L.

#### Phạm vi và mẫu số

| Nhóm | Case | Gốc | Sao | G | N | Mệnh đề M06 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| DETERMINISTIC | 2 | 5 | 2 | 7 | 7 | 22 |
| WORKFLOW, SINGLE_AGENT, MULTI_AGENT cộng lại | 18 | 45 | 18 | 63 | 63 | 198 |
| Native fallback và rescue | 2 | 4 | 0 | 4 | 4 | 16 |
| F08 | 6 | 6 | 6 | 12 | 12 | 48 |
| T03 gồm ADD/PATCH/REPLACE | 6 | 11 | 16 | 27 | 27 | 83 |
| T04 | 3 | 14 | 84 | 42 | 21 | 108 |
| Legacy một lần sao | 4 | 4 | 4 | 2 | 0 | 19 |
| SUMMARY-TIED | 1 | 0 | 0 | 0 | 0 | 5 |
| Tổng | 42 | 89 | 130 | 157 | 134 | 499 |

Tra `groups` theo writer/mode/outcome, `cases` theo strategy và từng chỉ số trong [JSON](e30/report.json). Mẫu số 0 ở case riêng là N/A. Matrix có SUCCESS cho cả bốn strategy, thêm FALLBACK và PARTIAL cho từng strategy AI dùng double. Mỗi tổ hợp có GENERATE (2 gốc, 0 sao, 8 mệnh đề) và REPLAN (3 gốc kể cả hai gốc trước REPLAN, 2 sao, 14 mệnh đề). Protected chỉ ở REPLAN. Hai ca SINGLE_AGENT native GENERATE qua HTTP loopback kiểm FALLBACK/RULE_BASED và PARTIAL/AI sau lỗi provider. DETERMINISTIC trong lock chỉ có SUCCESS. Lượt này không xác nhận riêng nhánh thiếu sức chứa của T02. D6 PASS 7/7 gồm đồng hạng trong corpus, 6 nhóm riêng và phép đo 7 SELECT cho cả 2 và 10 phiên.

**Đối chiếu GET.** Lượt đầu `capture` trên nền `086c6b0` PASS 98 test, evaluator ghi 280 GET chính nhưng T04 và F07 đi thẳng qua MockMvc. Chỉ dùng lượt `final` sau khi nối [mixedExplanation](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/PlanningWorkerRaceIntegrationTest.java) vào probe có sẵn. Hai lượt có cùng danh sách case và kết quả từng case. XML và JSONL của lượt cuối khớp theo endpoint, nhóm và HTTP. 438 dòng gồm 413 request chính, 22 cặp so tồn tại và 3 request đối chứng âm. Có 339 HTTP 200, 20 HTTP 400, 8 HTTP 401, 8 HTTP 403, 36 HTTP 404 và 2 HTTP 500 theo kịch bản.

| Nguồn | GET giải thích | GET revision |
| --- | ---: | ---: |
| Matrix và native | 114 | 32 |
| Manual và F08 | 39 | 0 |
| Copy và summary | 8 | 8 |
| T04 gồm 6 lần kiểm 404 sau archive | 124 | 0 |
| F07 gồm các lần chạy kế thừa | 9 | 0 |
| T06 | 46 | 33 |
| Tổng | 340 | 73 |

#### Lệnh và kiểm tra thực tế

Từ `BE/EduMate/EduMate`, JDK 21 UTC, Python 3.14, MySQL 8.4.9 riêng, worker nền tắt. Runner cục bộ tạo lock trước Gradle, đặt DB_USERNAME, DB_PASSWORD, DB_URL, JWT_SECRET_BASE64 và các biến W10_READ_AUDIT, W10_READ_AUDIT_EXCLUSIVE, W10_READ_AUDIT_DB_URL, W10_READ_AUDIT_SERVER_UUID rồi dừng container sau test. Init script chỉ đổi buildDir. [Evidence](evidence.md#t10-final) ghi vị trí artifact và cách nhận diện lượt chạy. Dùng tên thư mục mới nếu chạy lại.

```powershell
$w='D:/e30t10-086c6b0'
$env:PYTHONUTF8=1
powershell -NoProfile -ExecutionPolicy Bypass -File "$w/run.ps1" capture
python -X utf8 src/test/e30/evaluate.py evaluate "$w/capture" | Set-Content -Encoding UTF8 "$w/baseline.json"
powershell -NoProfile -ExecutionPolicy Bypass -File "$w/run.ps1" final
```

Hai lệnh bên trong runner, với E30_CAPTURE trỏ đến thư mục riêng của từng lượt

```powershell
python src/test/e30/evaluate.py init $env:E30_CAPTURE
./gradlew.bat --max-workers=2 --project-cache-dir $w/cache --init-script $w/init.gradle --console=plain test --tests '*E30*Test' --tests '*WeeklyStrategyRendererTest' --tests '*ReasonFactsReaderTest' --tests '*ReasonFactsWriterTest' --tests '*PlanningWorkerRaceIntegrationTest.exactEditableAuditOriginSurvivesTwoReplansAndApplies' --tests '*PlanningWorkerRaceIntegrationTest*F07NormalConfirmation*' --tests '*ArchivePreparationIntegrationTest.preparesAllWeeksAndAppliesAtomicallyWithReplay' --tests '*W10ReadSideEffectIntegrationTest'
```

Đánh giá và đối chứng sau capture, từ cùng thư mục backend

```powershell
$env:E30_CAPTURE="$w/final"
Get-ChildItem "$w/final" -File | Get-FileHash | ForEach-Object {"$($_.Hash)  $([IO.Path]::GetFileName($_.Path))"} | Set-Content "$w/before.sha256" -Encoding ascii
python -X utf8 src/test/e30/evaluate.py evaluate $env:E30_CAPTURE | Set-Content -Encoding utf8 "$w/report.json"
python "$w/verify.py"
python -m unittest discover -v -s src/test/e30
python src/test/e30/check_history.py $env:E30_CAPTURE --summaries
python src/test/e30/check_history.py $env:E30_CAPTURE --case-summaries
python D:/e30t06/controls.py $env:E30_CAPTURE
Get-ChildItem "$w/final" -File | Get-FileHash | ForEach-Object {"$($_.Hash)  $([IO.Path]::GetFileName($_.Path))"} | Set-Content "$w/after.sha256" -Encoding ascii
if (Compare-Object (Get-Content "$w/before.sha256") (Get-Content "$w/after.sha256")) {throw 'capture changed'}
Remove-Item Env:E30_CAPTURE
$env:JAVA_TOOL_OPTIONS='-Duser.timezone=UTC -XX:TieredStopAtLevel=1'
./gradlew.bat --max-workers=2 --project-cache-dir $w/cache --init-script $w/init.gradle --console=plain checkstyleTest pmdTest --continue
```

- **PASS** 98 lượt Java trong 17 XML, 0 lỗi, 0 bỏ qua. Ba đối chứng trên lịch thật trong DB thử phát hiện M02 0/1 và M05 0/1 FAIL như dự kiến, M10 thiếu 1/1. Lịch giữ nguyên. Tập rỗng và thiếu strategy giữ NOT VERIFIED, phản ví dụ giữ FAIL. Đối chứng ngoài Q ghi nhận JDBC write, ORM update rồi rollback và HTTP loopback.
- **PASS** 18 test Python. **PASS** 14 ca replay, mỗi ca xóa rồi làm sai bằng chứng trên bản sao (28 phép thử). **PASS** 7 đối chứng M05–M06 (4 NOT VERIFIED, 3 FAIL đúng dự kiến) và 11 đối chứng M07–M09 (6 NOT VERIFIED, 5 FAIL đúng dự kiến). **PASS** đối chiếu XML, JSONL, slot, nhãn legacy và SHA-256 trước/sau đối chứng cho cả 182 file.
- **FAIL** kiểm tra tĩnh bổ sung. Checkstyle báo 4 lỗi ở E30Corpus (import) và E30ReadSideProbe (import, độ dài dòng). PMD báo 6 lỗi ở E30ManualHistoryIntegrationTest (literal), E30SummaryEvidence (độ phức tạp) và W10ReadSideEffectIntegrationTest (literal, độ phức tạp). Cả năm file giữ nguyên từ `086c6b0`. Không có lỗi được báo ở file test đã sửa. Xem `static.log` và `build/reports/{checkstyle,pmd}/test.xml`. Đây là lỗi còn mở trước gate hồi quy.
- **NOT RUN** full regression gate, browser và bộ B theo phạm vi lượt này. Không đổi UX, policy, fixture hoặc rubric. Kết quả T10 không kết luận toàn bộ W10.

## Lịch sử kiểm chứng

Các trạng thái bên dưới áp dụng cho từng lượt tại thời điểm ghi nhận. Dùng [Phase 3](#phase3) để tra kết quả E30 hiện tại. Giữ riêng kết quả cũ và các lần chạy lỗi để truy vết.

### T08 chạy lại luồng chính · 25/12/2026

- **PASS trong fixture được kiểm; T08 toàn bộ chưa xác nhận.** Từ gốc repo, với MySQL 8.4 cô lập `127.0.0.1:15391/w10_t08_test`, backend JAR gate trước ở `19391`, Vite source FE hiện tại ở `15392` và tài khoản mô phỏng, chạy `$env:NODE_PATH="$env:TEMP/edumate-playwright/node_modules"; node .tmp/w10-t08-rerun/run.cjs`. Exit 0, log `.tmp/w10-t08-rerun/run2.log`, kết quả `.tmp/w10-t08-rerun/evidence/result.json`; ảnh cùng thư mục. Script là bản sao runner trước, đổi thư mục output. Chrome headless 1366×900 và 375×900; đã xem ảnh Planner mobile.
- Planner → giải thích → Apply → Calendar → giải thích PASS, response 200; Tab/Shift+Tab, Escape, trả focus và giữ thay đổi ghim chưa lưu PASS. Không prefetch explanation, mỗi lần mở được đo gửi một GET; chỉ có POST Apply trong các request ghi từ browser. Overflow ngang trang đo 0. Cùng logical ID qua revision 1→2 hiển thị text/factors khớp; hai đầu tuần khác mở thành công. Thiếu auth 401, session thiếu và chủ khác 404; retry được kiểm bằng một 500 tiêm rồi GET API thật 200.
- **Lượt chuẩn bị FAIL trước nghiệp vụ:** backend đầu bị từ chối MySQL do mật khẩu fixture, đã sửa cấu hình; runner đầu fetch thất bại do backend chưa sẵn sàng, sau health UP chạy lại PASS. Không đo SQL/provider, không chạy thiết bị vật lý hoặc lặp toàn bộ fixture null/JSON sai. Backend dùng JAR gate trước, không phải build mới trong lượt này. Tiêu đề danh sách trên mobile xuống nhiều dòng; chưa có ngưỡng thiết kế riêng để kết luận lỗi. Các dịch vụ thử nghiệm đã tắt.

<a id="t06-m07-m09"></a>
### T06 và M07–M09 · 27/12/2026 · focused

**PASS** trong capture mới `D:/e30t06/focused`. [D4](../../dev-plan/W10-explanation/detail-design.md) và [T06](../../dev-plan/W10-explanation/test-plan-report.md) được đối chiếu trên hai GET qua MockMvc, JWT, MySQL 8.4 riêng và worker tắt. `side-effects.jsonl` có 79 request T06, 11 request bổ sung từ các fixture copy, manual và native dùng chung probe, cùng 22 bản ghi so sánh. Các cặp không cộng thêm vào mẫu số. Xem `D:/e30t06/report.json`, `focused.log` và XML trong `D:/e30t06/build/test-results/test`.

| Metric | Kết quả | Bằng chứng |
| --- | --- | --- |
| M07 | PASS 0/46 | 27 explanation và 19 revision. 0/22 cặp khác status, code hoặc body sau chuẩn hóa requestId. Thiếu đăng nhập, JWT hết hạn, ADMIN, thiếu role, thiếu profile, hai chiều khác chủ, sai tuần, ghép chéo revision và session, allocationId khác logical ID và ID vắng. |
| M08 | PASS 0/90 | 53 explanation và 37 revision. Tổng và max từng kênh provider, ba strategy và HTTP tới provider loopback đều 0. |
| M09 | PASS 0/90 | Cùng tập request. Tổng và max SQL ghi, Hibernate entity writes và thay đổi fingerprint đều 0. Không thấy flush. |

- **PASS** 9 test Java, 0 bỏ qua. Có 22 HTTP 200, 20 HTTP 400, 8 HTTP 401, 8 HTTP 403, 30 HTTP 404 và 2 HTTP 500. Kiểm ID sai kiểu, tràn long, 0 và âm tại từng segment. Đọc lặp cả hai nhánh explanation, revision draft stale và lịch sử cùng logical ID. Header owner 7 khác snapshot 0. Đối chứng ngoài Q phát hiện 1 JDBC update, 1 ORM update có flush rồi rollback và 1 HTTP loopback.
- **PASS** 8 test Python và 11 đối chứng trên bản sao capture. Thiếu retry, cặp, HTTP, ORM hoặc sai principal, allocation trả NOT VERIFIED. Lộ body, sai code, rò dữ liệu, HTTP hoặc ORM dương trả FAIL, kể cả khi kênh khác thiếu. Evaluator chỉ bỏ `T06_COMPLETE_NEGATIVE_REQUEST_MATRIX` khi cả ba metric PASS.
- **FAIL trước sửa** `audit2` trả 404 cho planId 0 ở GET revision. Bổ sung kiểm tra ID dương trong `PlanningQueryService.revision`, lượt `audit3` và `focused` PASS. Hai lần chuẩn bị trước đó không vào test do giới hạn native AIO và tham số host MySQL. Runner tắt native AIO riêng cho container thử, dùng host loopback tường minh.
- **NOT RUN** toàn suite, toàn corpus và kiểm tra OpenAPI riêng. Không suy kết quả ngoài M07–M09 từ capture này. HTTP chỉ đo trên các endpoint provider đã cấu hình.

Lệnh ở `BE/EduMate/EduMate`, JDK 21 UTC. Runner local tạo MySQL 8.4 mới trên port loopback động, đặt DB_URL, DB_USERNAME, DB_PASSWORD và W10_READ_AUDIT, W10_READ_AUDIT_EXCLUSIVE, W10_READ_AUDIT_DB_URL, W10_READ_AUDIT_SERVER_UUID theo server riêng. Runner khởi tạo E30_CAPTURE trước Gradle rồi dừng container. Các lượt trước dùng cùng runner với tên baseline, audit1, audit2, audit3 và chỉ hai bộ test W10ReadSideEffectIntegrationTest, E30ReadSideProbeTest.

```powershell
$w='D:/e30t06'
powershell -NoProfile -ExecutionPolicy Bypass -File D:/e30t06/run.ps1 focused
# Hai lệnh trong runner
python src/test/e30/evaluate.py init $env:E30_CAPTURE
./gradlew.bat --max-workers=2 --project-cache-dir $w/cache --init-script $w/init.gradle --console=plain test --tests '*W10ReadSideEffectIntegrationTest' --tests '*E30ReadSideProbeTest' --tests '*E30StrategyMatrixIntegrationTest.nativeFailureFallbackAndRescue' --tests '*E30ManualHistoryIntegrationTest.manualSameSlotPatchPreservesDecisionButTaskReplacementCreatesNewOne' --tests '*E30CopyHistoryIntegrationTest.tiedDayAndTaskSummaryMatchesExactRevisionGet'
# Sau runner
python -X utf8 src/test/e30/evaluate.py evaluate $w/focused | Set-Content -Encoding utf8 $w/report.json
python $w/controls.py $w/focused
Set-Location src/test/e30
python -m unittest test_side_effects
```

<a id="m05-m06"></a>
### M05 và M06 · 27/12/2026 · focused

Theo [rubric](../../dev-plan/W10-explanation/test-plan-report.md), **M05 PASS 130/130 cặp**, thêm 27/27 summary đọc lại khớp owner, plan, revision và text. **M06 PASS 0/499 mệnh đề thiếu căn cứ**. 16 case thiếu summary bổ sung 81 mệnh đề. Ba case LEGACY-NULL, INCOMPLETE và MISMATCH không có G nhưng summary dùng cho M05 vẫn có 12 mệnh đề phải chấm. Tổng 406 + 81 + 12. Không tính lượt lặp vào 219 khóa canonical hoặc mẫu số cặp.

Dùng nền `2c52b22` và [capture T09 bên dưới](#e30-t09). Đây là kết quả ghép hai lượt. Trong bản sao `D:/e30m56/combined`, thay đúng 29 artifact thuộc hợp hai danh sách thiếu của `D:/e30t09/report.json` sau kiểm tra lock, manifest và thời điểm capture. Giữ 13 case còn lại và 6 nhóm D6 gốc. Không thiếu hoặc loại artifact. Matrix REPLAN đọc lại bằng MockMvc, các fixture lịch sử qua PlanningQueryService trên revision của slot đã đọc. Oracle đối chiếu nguyên văn theo fixture và lưu từng mệnh đề. Không kết luận lại các metric khác.

- **PASS** 39 integration (4 legacy, 12 manual/F08, 20 matrix, 3 T04), 0 bỏ qua. Phương thức matrix chạy cả 10 GENERATE, không thay các artifact này. XML `D:/e30m56/build/test-results/test`, log `focused.log`, kết quả `D:/e30m56/report.json`. Lượt thăm dò `inspect` **FAIL** compile do biến kind ngoài phạm vi. Đã dùng seed T04, `inspect2` và `focused` **PASS**.
- **PASS** 10 unit Python và 7 đối chứng trên bản sao giữ điểm PASS cũ. Thiếu lượt lặp, sai binding, mất summary hoặc danh sách mệnh đề rỗng cho NOT VERIFIED. Đổi text lặp, đánh dấu mệnh đề sai hoặc đổi text so với oracle cho FAIL.
- **NOT RUN** toàn suite, tạo lại corpus và chạy lại T09 theo phạm vi owner yêu cầu.

Lệnh từ `BE/EduMate/EduMate`, JDK 21 UTC, MySQL 8.4 riêng tại 127.0.0.1:15495/app_test. Runner local đặt biến môi trường và gọi `python src/test/e30/evaluate.py init D:/e30m56/focused` trước Gradle. Các lượt thăm dò dùng cùng runner với đối số probe, inspect, inspect2.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File D:/e30m56/run.ps1 focused
# Lệnh Gradle trong runner với $w='D:/e30m56'
./gradlew.bat --max-workers=2 --project-cache-dir $w/cache --init-script $w/init.gradle --console=plain test --tests '*E30CopyHistoryIntegrationTest.legacyCorpusOriginAndManualCopy' --tests '*E30ManualHistoryIntegrationTest.manualSameSlotPatchPreservesDecisionButTaskReplacementCreatesNewOne' --tests '*E30ManualHistoryIntegrationTest.overlapHistory' --tests '*E30ManualHistoryIntegrationTest.sourceAndOverride' --tests '*E30ManualHistoryIntegrationTest.draft*' --tests '*PlanningWorkerRaceIntegrationTest.exactEditableAuditOriginSurvivesTwoReplansAndApplies' --tests '*E30StrategyMatrixIntegrationTest.publicStartAndRealWorker'
python D:/e30m56/overlay.py
Set-Location src/test/e30
python -m unittest test_summary_evidence test_evaluate test_partial_evaluate
python -X utf8 evaluate.py evaluate D:/e30m56/combined | Set-Content -Encoding utf8 D:/e30m56/report.json
python check_history.py D:/e30m56/combined --case-summaries
```

<a id="e30-t09"></a>
### E30 tổng hợp và T09 · 27/12/2026

**T09 PASS trong fixture backend. E30 NOT VERIFIED.** Một capture mới từ nền `912cc21` cùng thay đổi test tại `2c52b22`. Lock 48 mục gồm 42 case corpus và 6 nhóm D6 bổ sung. Không thiếu case, không có artifact bị loại. 219 khóa owner/plan/revision/logical khác nhau, 89 quyết định gốc và 130 bản sao. Không cộng lượt đọc lại, đối chứng âm hoặc tuần rỗng vào S.

| Chỉ số | Kết quả | Phạm vi và giới hạn |
| --- | --- | --- |
| M01 | PASS 157/157 | G có căn cứ theo oracle fixture. |
| M02 | PASS 134/134 | N gồm 74 gốc và 60 bản sao. Cả 74/74 quyết định mới đạt trên mọi lượt đã khai báo. |
| M03 | PASS 157/157 | G dài 20–60 từ. |
| M04 | PASS 157/157 | G có 1–2 câu theo bộ chấm. |
| M05 | NOT VERIFIED 130/130 | Cặp lịch sử khớp. 27 case có cặp còn thiếu summary lặp theo từng case. Không cộng T09 vào mẫu cặp phiên. |
| M06 | NOT VERIFIED 0/406 | 406 mệnh đề trong ledger có đối chứng. 16 case có mệnh đề nhưng thiếu summary tương ứng. Các phép so D6 bổ sung tính riêng. |
| M07 | NOT VERIFIED 0/20 | 10 request âm mỗi endpoint, thêm 5 cặp so tồn tại mỗi endpoint, 0/10 khác status, code hoặc body sau chuẩn hóa request ID. Chưa đủ ma trận T06. |
| M08 | NOT VERIFIED 0/222 | 177 GET explanation, 45 GET revision. Spy provider và strategy tổng và max 0. Outbound 0 trên 16 và 15 lượt, chưa đo 161 và 30 lượt tương ứng. |
| M09 | NOT VERIFIED 0/222 | Cùng hai nhóm, SQL ghi và thay đổi fingerprint tổng và max 0. Ghi ORM 0 trên 161 và 30 lượt, chưa đo 16 và 15 lượt. Chưa chứng minh đủ Q, đặc biệt chuỗi T04 ngoài probe. |
| M10 | NOT VERIFIED · chỉ báo cáo | L thiếu 62/85, grounded 23/85, khác 0/85. NULL, INCOMPLETE, MISMATCH mỗi loại 2 thiếu, VALID 2 grounded qua một lần copy. T04 qua sáu lần copy mỗi gốc có 28 thiếu và 14 grounded trong legacy, 28 thiếu và 7 grounded trong mixed. Không đặt ngưỡng đạt. |

| Nhóm | Case | Gốc | Sao | G | N | Mệnh đề |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| DETERMINISTIC | 2 | 5 | 2 | 7 | 7 | 22 |
| WORKFLOW, SINGLE_AGENT, MULTI_AGENT mỗi strategy | 6 | 15 | 6 | 21 | 21 | 66 |
| Native fallback và rescue | 2 | 4 | 0 | 4 | 4 | 16 |
| F08 | 6 | 6 | 6 | 12 | 12 | 24 |
| T03 gồm ADD/PATCH/REPLACE | 6 | 11 | 16 | 27 | 27 | 55 |
| T04 | 3 | 14 | 84 | 42 | 21 | 84 |
| Legacy một lần copy | 4 | 4 | 4 | 2 | 0 | 2 |
| SUMMARY-TIED | 1 | 0 | 0 | 0 | 0 | 5 |

Matrix chạy GENERATE và REPLAN, DETERMINISTIC chỉ SUCCESS, ba strategy còn lại có SUCCESS, FALLBACK và PARTIAL với double. Hai ca native GENERATE dùng SINGLE_AGENT với HTTP loopback, terminal PROVIDER_FAILED. Một request dẫn đến FALLBACK/RULE_BASED, hai request gồm validate rồi lỗi dẫn đến PARTIAL/AI, mỗi ca đủ 120 phút. Evaluator kiểm receipt, nguồn, revision, factor và text. F08, T03, T04 qua kiểm tra history. Chỉ còn gap cứng `T06_COMPLETE_NEGATIVE_REQUEST_MATRIX`. Xem `groups`, `cases`, `incompleteCases` và `verifiedFixtures` trong `D:/e30t09/report.json` cho từng writer, mode, outcome và case. Trạng thái chưa đủ bằng chứng của từng metric vẫn được giữ khi gap riêng đã đóng.

**T09 · 7/7 nhóm PASS.** Oracle độc lập so nguyên văn. Renderer kiểm một phiên qua nửa đêm theo ngày bắt đầu, khoảng cách 0, 86400, 86401 và −1 giây riêng biệt, thiếu zone, trùng logical ID và tuần rỗng. Mẫu 240 phút có ngày 60/120/60, hai task 150/90, hai phiên gần hạn. Đảo thứ tự giữ nguyên, bỏ một fact mất cả câu gần hạn. Biên 100/101 từ gọi trực tiếp hàm ghép câu bằng reflection với chuỗi tổng hợp vì mẫu công khai ngắn hơn. GET hai ngày và hai task đồng hạng với facts null giữ nguyên sau sửa task. Sáu GET cùng revision 13 qua draft, Apply, check-in, chuyển phiên ở revision mới, đổi zone hồ sơ và archive task bằng SQL giữ nguyên từng ký tự. Archive/Apply thật trả revision 11 ACTIVE rỗng với summary null qua query service. General log ghi 7 SELECT cho cả 2 và 10 phiên. Không ngoại suy cho mọi kích thước tuần.

**T11 bộ B.** [Phiếu đọc](t11/phieu-doc-mu-b.md) gồm 9 giải thích và 5 tóm tắt. [Mapping riêng](t11/mapping-rieng-b.md) ghi khóa của từng mẫu. Đọc và chấm bộ B **NOT RUN**. Giữ nguyên hai phiếu cũ và kết quả cũ.

**Lệnh và môi trường.** Từ `BE/EduMate/EduMate`, JDK 21, Python 3.14, MySQL 8.4.9 riêng tại 127.0.0.1:15493/app_test, root và mật khẩu thử qua DB_USERNAME, DB_PASSWORD. Hai lần khởi tạo Docker đầu FAIL trước test do native AIO. Server dùng `--innodb-use-native-aio=OFF`. Init script chỉ đổi buildDir thành `D:/e30t09/build`. UUID lấy từ server riêng, general log trống trước capture. Log `D:/e30t09/pre.log`, `run.log`, XML `build/test-results/test/` và lock, JSON trong `capture/` cùng thư mục gốc. Không lưu bí mật vào repo.

```powershell
$w='D:/e30t09'
$env:DB_URL='jdbc:mysql://127.0.0.1:15493/app_test?allowPublicKeyRetrieval=true&useSSL=false'
$env:JAVA_TOOL_OPTIONS='-Duser.timezone=UTC -XX:TieredStopAtLevel=1'
$env:JWT_SECRET_BASE64=[Convert]::ToBase64String([byte[]]::new(32))
$env:PYTHONUTF8=1
./gradlew.bat --max-workers=2 --project-cache-dir $w/cache --init-script $w/init.gradle --console=plain test --tests '*E30CopyHistoryIntegrationTest.*Summary*' --tests '*E30IndependentEvidenceTest' --tests '*ArchivePreparationIntegrationTest.preparesAllWeeksAndAppliesAtomicallyWithReplay' checkstyleTest pmdTest --continue
$env:W10_READ_AUDIT='true'; $env:W10_READ_AUDIT_EXCLUSIVE='true'; $env:W10_READ_AUDIT_DB_URL=$env:DB_URL; $env:W10_READ_AUDIT_SERVER_UUID='325d8443-015b-11f2-97e0-1aa563af392d'; $env:E30_CAPTURE="$w/capture";
python src/test/e30/evaluate.py init $env:E30_CAPTURE
./gradlew.bat --max-workers=2 --project-cache-dir $w/cache --init-script $w/init.gradle --console=plain test --tests '*E30*Test' --tests '*WeeklyStrategyRendererTest' --tests '*ReasonFactsReaderTest' --tests '*ReasonFactsWriterTest' --tests '*PlanningWorkerRaceIntegrationTest.exactEditableAuditOriginSurvivesTwoReplansAndApplies' --tests '*PlanningWorkerRaceIntegrationTest*F07NormalConfirmation*' --tests '*ArchivePreparationIntegrationTest.preparesAllWeeksAndAppliesAtomicallyWithReplay' --tests '*W10ReadSideEffectIntegrationTest' checkstyleTest pmdTest --continue
python src/test/e30/evaluate.py evaluate $env:E30_CAPTURE
python -m unittest discover -s src/test/e30
python src/test/e30/check_history.py D:/e30t09/capture --summaries
git diff --check
```

Lượt đầu **PASS** 7 test Java và Checkstyle, **FAIL** PMD do lặp chuỗi source. Sau khi dùng hằng SOURCE, capture **PASS** 98 lượt Java trong 17 XML, 0 lỗi, 0 skip, gồm hai test F07 nested mỗi test chạy ba lần. CheckstyleTest và pmdTest **PASS**. Python **PASS** 14/14. Replay **PASS** 14 ca, mỗi ca thử thiếu và sửa sai trên bản sao. Diff **PASS**. Full gate, browser và Prompt 6 **NOT RUN**.

<a id="e30-history"></a>
### E30 lịch sử F08, T03, T04 · 26/12/2026

**PASS cho ba nhóm history trong capture `final`.** Chạy tuần tự trên MySQL 8.4 riêng tại `127.0.0.1:15489/edumate_test`, JDK 21, từ `BE/EduMate/EduMate`. Gán `DB_USERNAME=root`, mật khẩu riêng qua `DB_PASSWORD`, `DB_URL=jdbc:mysql://127.0.0.1:15489/edumate_test?allowPublicKeyRetrieval=true&useSSL=false`, `JAVA_TOOL_OPTIONS=-Duser.timezone=UTC -XX:TieredStopAtLevel=1`. Init script chỉ đổi thư mục build thành `D:/e30hist/build`. Trước mỗi lượt, khai báo case và slot trong Java/Python, đặt `$w='D:/e30hist'`, `$env:E30_CAPTURE="$w/$id"` với ID mới, chạy `python src/test/e30/evaluate.py init $env:E30_CAPTURE` trên thư mục trống. Chạy `python src/test/e30/evaluate.py evaluate $env:E30_CAPTURE` sau capture. Các lock cũ phản ánh danh mục tại thời điểm chạy, dùng lock mới khi chạy lại.

| ID | Kết quả kiểm tập trung |
|---|---|
| f2 | **PASS 22**. Hai Instant 05:30Z và 06:30Z cùng 01:30 New York. Writer với cuối phiên 04:30Z cho 60 và 120 phút, D6 thử 1440 và 1500 phút. Sáu cặp GENERATE, REPLAN, MANUAL kiểm GET, v1 và bản sao sau đổi hạn và zone sang UTC. Các slot tích hợp ban ngày qua verifier. f1 **FAIL** hai lượt REPLAN khi publish, tách persistence context giữa tạo run, claim và worker rồi chạy lại. |
| t4 | **PASS 13** gồm F08 chạy lại. Ba nguồn AI, RULE_BASED và MANUAL qua PATCH cùng giờ, đổi hạn và sở thích, từ chối busy, xác nhận ghim, từ chối fingerprint cũ, xác nhận bỏ ghim, sửa dòng khác rồi REPLAN exact và Apply. Kiểm hai audit, pinned và origin riêng. Có thêm, đổi task trên draft và active, đổi độ dài, dời giờ, sửa quá khứ và cấp ID mới khi dời sang tương lai. t1, t2 **PASS** các lát cắt trước. t3 **FAIL** khi candidate thiếu demand. Sửa fixture bằng GENERATE đủ rồi REMOVE qua editor. |
| h1 | **PASS 4** gồm tuần trống hợp lệ và ba chuỗi với dữ liệu gốc legacy, v1, hỗn hợp. Mỗi chuỗi có hai REPLAN/Apply, hai lần thêm course khác rồi Archive/Apply và replay. Đối chiếu protected, editable, tuple, audit, origin, GET qua bảy revision, 200 ở bản cũ và 404 sau loại. Đổi hạn và buổi, đổi UTC sang Europe/London cùng offset mùa đông. Oracle dùng hạn đầu vào cố định. |
| final | **PASS 46 lượt Java**, không lỗi hoặc skip, gồm hai test nested F07 chạy lặp ba lần. **PASS** Checkstyle. **FAIL** lệnh Gradle tổng hợp do PMD còn 9 vi phạm tại E30CorpusScorer, E30CorpusTest, E30StrategyMatrixIntegrationTest và W10ReadSideEffectIntegrationTest ngoài diff. Lượt history trước đó có thêm hai vi phạm complexity trong manifest, đã sửa. |

Lệnh tương ứng các dòng trên, theo thứ tự. Log `D:/e30hist/<id>.log`, XML `D:/e30hist/<id>-TEST-*.xml`, artifact và lock `D:/e30hist/<id>/`, báo cáo `D:/e30hist/<id>.json` lưu cục bộ.

```powershell
./gradlew.bat --max-workers=2 --project-cache-dir $w/cache --init-script $w/init.gradle test --tests '*ReasonFactsWriterTest' --tests '*E30ManualHistoryIntegrationTest.overlapHistory' --tests '*WeeklyStrategyRendererTest' --console=plain
./gradlew.bat --max-workers=2 --project-cache-dir $w/cache --init-script $w/init.gradle test --tests '*E30ManualHistoryIntegrationTest' --console=plain
./gradlew.bat --max-workers=2 --project-cache-dir $w/cache --init-script $w/init.gradle test --tests '*PlanningWorkerRaceIntegrationTest.exactEditableAuditOriginSurvivesTwoReplansAndApplies' --tests '*ArchivePreparationIntegrationTest.preparesAllWeeksAndAppliesAtomicallyWithReplay' --console=plain
./gradlew.bat --max-workers=2 --project-cache-dir $w/cache --init-script $w/init.gradle test --tests '*PlanningWorkerRaceIntegrationTest.exactEditableAuditOriginSurvivesTwoReplansAndApplies' --tests '*ArchivePreparationIntegrationTest.preparesAllWeeksAndAppliesAtomicallyWithReplay' --tests '*PlanningWorkerRaceIntegrationTest*F07NormalConfirmation*' --tests '*ReasonFactsReaderTest' --tests '*ReasonFactsWriterTest' --tests '*WeeklyStrategyRendererTest' --tests '*E30ManualHistoryIntegrationTest' checkstyleTest pmdTest --continue --console=plain
python -m unittest discover -s src/test/e30 -p 'test*evaluate.py'
python src/test/e30/check_history.py D:/e30hist/final
```

- **PASS** 6 test Python và 5 cặp đối chứng thiếu/sai (zone, deadline, pinned, malformed, override origin). Capture cuối có 15 artifact, 137 GET phân biệt, 106/106 cặp sao khớp, 77 lượt legacy gồm 56 thiếu căn cứ và 21 grounded. Không có artifact invalid. MySQL cột JSON lưu chuỗi chứa payload hỏng, kiểm cú pháp JSON hỏng trực tiếp tại reader và kiểm cả hai offset legacy. MANUAL_EDIT và PRESERVED_PIN trả thiếu căn cứ.
- **Giới hạn**. AI ở T03 dùng candidate fixture qua worker, không gọi provider ngoài. Audit ban đầu của T04 được gieo trực tiếp, T03 và F07 có xác nhận qua production. Chưa chạy tích Descartes của các nguồn với mọi nhánh F07 hoặc toàn bộ ma trận giả mạo âm T03–T04. **NOT RUN** toàn suite và 27 case khác của corpus trong lượt này. T02 native, T06 và T09 vẫn hiện trong báo cáo tập trung. Không suy PASS toàn bộ T01–T04, M01–M10 hay E30 từ các lượt trên.


<a id="t02-native"></a>
### T02 · Native fallback và worker rescue · 26/12/2026

- **PASS hai fixture bắt buộc. E30 tổng thể NOT VERIFIED ở lượt này.** Từ gốc repo chạy `powershell -NoProfile -ExecutionPolicy Bypass -File .tmp/w10-e30-native-final-run.ps1`. Script khởi tạo MySQL 8.4 cô lập `127.0.0.1:15532/app_test`, UTC, chạy `evaluate.py init` trước capture. Từ `BE/EduMate/EduMate` chạy `./gradlew.bat --no-daemon --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx256m -XX:MaxMetaspaceSize=256m' --project-cache-dir D:/CodeLearning/NoteRepo/.tmp/w10-e30-native-final-20261226/cache --init-script D:/CodeLearning/NoteRepo/.tmp/w10-e30-native-final-20261226/build.init.gradle test --tests '*E30StrategyMatrixIntegrationTest.nativeFailureFallbackAndRescue' checkstyleTest --console=plain`. **2 test PASS, 0 lỗi, 0 bỏ qua. Checkstyle PASS.** Log, XML, manifest, capture và kết quả ở `.tmp/w10-e30-native-final-20261226/`. Server đã tắt.
- SINGLE_AGENT thật gọi provider HTTP loopback. Lỗi ngay dẫn đến FALLBACK/RULE_BASED. Ở lượt kia, strategy gọi `validate_plan`, nhận `VALIDATED` và candidateRef, sau đó provider lỗi. Worker xuất candidate với PARTIAL/AI. Cả hai qua worker, persistence và GET giải thích. Test đối chiếu receipt, strategy, outcome, termination, provenance, ReasonFacts, ID, thời điểm, deadline, factor, text và summary với fixture hoặc allocation vật lý. Hai allocation đáp ứng đủ 120 phút. PARTIAL ở đây là worker rescue sau lỗi provider. Không dùng strategy double hay đổi orchestration policy.
- Capture có 4 lượt đọc chuẩn, `invalid=[]`, M01–M04 mỗi metric 4/4, M06 16/16, M05 N/A (0/0 cặp). Còn 27 case khác chưa chạy trong lượt này. Hai case native được đăng ký trước capture. Evaluator chỉ bỏ gap T02 khi cả hai artifact đầy đủ và các quan sát liên quan đạt. Lượt đầu `.tmp/w10-e30-native-20261226/` có 2 test PASS nhưng **Checkstyle FAIL** một dòng quá dài. Đã sửa và chạy lại như trên.
- **PASS** 10/10 test Python với `& 'D:/DoAn/agent-tools-skills-lab/.venv/Scripts/python.exe' -m unittest discover -s BE/EduMate/EduMate/src/test/e30 -v`, gồm kiểm tra thiếu một case hoặc có phản ví dụ vẫn giữ T02 mở. `git diff --check` PASS. Toàn bộ corpus và backend gate **NOT RUN** trong lượt này.

### T10 · E30 replay và bộ chấm · 26/12/2026

- **PASS test, E30 tổng thể NOT VERIFIED.** Từ gốc repo chạy `powershell -NoProfile -ExecutionPolicy Bypass -File .tmp/w10-e30-freeze-run.ps1`. Script tạo MySQL 8.4 cô lập `127.0.0.1:15523/app_test`, UTC, khóa corpus trước capture, bật audit độc quyền và chạy Gradle `test` với `E30StrategyMatrixIntegrationTest`, `E30ManualHistoryIntegrationTest`, `E30CopyHistoryIntegrationTest`, `PlanningWorkerRaceIntegrationTest.exactEditableAuditOriginSurvivesTwoReplansAndApplies`, `W10ReadSideEffectIntegrationTest`, `E30CorpusTest`, `E30NegativeControlMetricsTest`. **43 test PASS, 0 failure/error/skipped**; log `.tmp/w10-e30-freeze-20261226/run.log`, XML cùng thư mục `build/test-results/test/`, capture và kết quả tại `capture/`, `result.json`. Server thử nghiệm đã tắt. Lượt trước `.tmp/w10-e30-complete-run.ps1` **FAIL** do thiếu UUID và khai báo server audit độc quyền, không phải bằng chứng lỗi sản phẩm.
- **PASS Python:** `& 'D:/DoAn/agent-tools-skills-lab/.venv/Scripts/python.exe' -m unittest discover -s BE/EduMate/EduMate/src/test/e30 -v`: 6/6 PASS. Có đối chứng artifact thiếu lượt đọc vẫn giữ FAIL, và side effect dương vẫn FAIL dù thiếu corpus. `git diff --check` PASS.
- **Coverage quan sát:** 27/27 case khai báo có artifact, 96 canonical reads, `missing=[]`, `invalid=[]`. M01 85/85; M02 78/78; M03 85/85; M04 85/85; M05 37/37 cặp; M06 254/254 mệnh đề được hỗ trợ (0 không hỗ trợ). M10 11 insufficient, 7 grounded hợp lệ, 0 other trên 18 lượt legacy. Đây là số quan sát, không phải PASS toàn bộ.
- **M07–M09 NOT VERIFIED:** M07 0/8 dấu hiệu lộ được ghi trên hai endpoint; chưa so đầy đủ status/code/body với ID vắng. M08 trên 164 request (132 explanation, 32 revision): provider spy 0, outbound đo được 0 trên 21 và chưa đo 143. M09 trên 164 request: SQL ghi 0, fingerprint không đổi; ORM ghi 0 trên 143 và chưa đo 21. Mỗi kênh báo tổng và max riêng; không suy kênh chưa đo bằng 0. Ma trận Q/T06 còn thiếu.
- Fixture `SUMMARY-TIED` đọc lại summary cùng revision sau đổi title/deadline task; không cộng lượt lặp vào canonical reads hoặc mẫu số cặp M05. Summary khác gây FAIL ngay cả khi corpus thiếu. Lượt focused `powershell -NoProfile -ExecutionPolicy Bypass -File .tmp/w10-e30-summary-final-run.ps1`: 9 unit và 1 integration PASS; capture `.tmp/w10-e30-summary-final-20261226/capture/`.
- **Gap còn lại:** DST overlap theo writer và lịch sử sau đổi zone/hạn; biến thể manual/override theo nguồn; legacy malformed/protected/editable và archive; summary D6 biên, thiếu căn cứ, rỗng và các biến thể stability; native fallback/rescue thay cho matrix double; toàn bộ ma trận principal, binding, lỗi và hai endpoint T06. Danh sách machine-readable và metric bị ảnh hưởng ở `BE/EduMate/EduMate/src/test/e30/coverage_gaps.py`. Không đổi tiêu chí và không suy đủ coverage từ 27 artifact.

### T04 · mixed history · 26/12/2026

- **PASS fixture tập trung:** Từ gốc repo chạy `powershell -NoProfile -ExecutionPolicy Bypass -File .tmp/w10-e30-t04-run.ps1`; MySQL portable cô lập `127.0.0.1:15501/app_test`, JVM UTC, manifest được khóa trước capture. Script chạy từ `BE/EduMate/EduMate`: `./gradlew.bat --no-daemon --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx256m -XX:MaxMetaspaceSize=256m' --project-cache-dir D:/CodeLearning/NoteRepo/.tmp/w10-e30-t04-20261226/cache --init-script D:/CodeLearning/NoteRepo/.tmp/w10-e30-t04-20261226/build.init.gradle test --tests '*PlanningWorkerRaceIntegrationTest.exactEditableAuditOriginSurvivesTwoReplansAndApplies' --console=plain`. **1 test PASS, 0 failure/error/skipped**; log `.tmp/w10-e30-t04-20261226/run.log`, XML trong `.tmp/w10-e30-t04-20261226/build/test-results/test/`. Server đã tắt.
- Test đi qua production services và GET endpoint bằng MockMvc; đối chiếu ba quyết định v1, legacy-valid, legacy-null qua origin, hai REPLAN/Apply, manual copy và Archive/Apply. Kiểm tuple, source, facts, provenance và status/text/factors; v1 và legacy-valid có oracle text/factors, legacy-null phải trả insufficient. Fixture dựng dữ liệu lịch sử legacy trong DB thử nghiệm; không giả lập GET hay artifact.
- **Capture PASS về cấu trúc fixture:** `.tmp/w10-e30-t04-20261226/capture/T04-MIXED-HISTORY-corpus.json`; `evaluate.py evaluate` ghi `.tmp/w10-e30-t04-20261226/result.json`: 15 canonical reads, 12 cặp, `invalid: []`; 26 case khác thiếu do lượt này chỉ chạy fixture tập trung. Đây không phải replay toàn corpus; E30 tổng thể và các metric tổng hợp vẫn **NOT VERIFIED**. Không sửa manifest hay evaluator.

### T10 · kiểm tra bộ chấm E30 · 25/12/2026

- **Bộ chấm đã sửa:** `E30CorpusScorer` không cho câu GROUNDED rỗng đạt M01; M06 không thể PASS nếu text summary hoặc câu GROUNDED khác oracle mà chưa có kết luận từng mệnh đề. Nếu đã có phản ví dụ, M06 vẫn FAIL. `E30Corpus` phân loại legacy GROUNDED chỉ khi đạt kiểm tra hợp đồng, oracle, căn cứ và định dạng; phản hồi insufficient sai hợp đồng hoặc có text được tính vào `other`. `evaluate.py` cộng số liệu legacy do scorer tính và kiểm tra tính hợp lệ của tổng trước khi báo M10; không tự suy ra M07–M09 từ corpus thiếu số liệu quan sát.
- **Java unit PASS:** Từ `BE/EduMate/EduMate`, đặt `JAVA_TOOL_OPTIONS=-Duser.timezone=UTC`, chạy `./gradlew.bat --no-daemon --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx256m -XX:MaxMetaspaceSize=256m' --project-cache-dir D:/CodeLearning/NoteRepo/.tmp/w10-score/cache --init-script D:/CodeLearning/NoteRepo/.tmp/w10-score/build.init.gradle test --tests '*E30CorpusTest' --tests '*E30NegativeControlMetricsTest' --console=plain`. **7 test PASS, 0 failure/error/skipped** (6 corpus, 1 negative-control); log `.tmp/w10-score/test-final.log`, XML `.tmp/w10-score/build/test-results/test/`. Init script đặt build tại `.tmp/w10-score/build`.
- **Python unit PASS:** `& 'C:/Program Files/PostgreSQL/18/pgAdmin 4/python/python.exe' -c "import sys, unittest; sys.path.insert(0, 'D:/CodeLearning/NoteRepo/BE/EduMate/EduMate/src/test/e30'); unittest.main(module='test_evaluate', verbosity=2)"` chạy **3 test PASS**. Test mới xác nhận evaluator dùng thống kê `other` do scorer cung cấp và M10 vẫn NOT VERIFIED khi corpus chưa đủ. Trước đó, `python -m unittest -v test_evaluate.py` **FAIL trước khi chạy test** vì Python trên WindowsApps không truy cập được; dùng `-m unittest` với Python đóng gói mà không thêm đường dẫn module cũng **FAIL** vì không tìm thấy `test_evaluate`. Lệnh sau cùng thêm đường dẫn tường minh và PASS.
- Đây là kiểm thử bộ chấm, **không phải** bằng chứng toàn bộ T10 hay M01–M10 đạt; các kết quả replay và giới hạn được ghi ở phần riêng bên dưới.

### T10 replay corpus · 25/12/2026

- **PASS từng phần; T10 toàn bộ NOT VERIFIED.** Từ gốc repo chạy `powershell -NoProfile -ExecutionPolicy Bypass -File .tmp/w10-e30-replay/run.ps1`. Script tạo MySQL 8.4.13.1 riêng `127.0.0.1:15491/app_test`, JVM UTC, khóa manifest trước chạy và gọi từ `BE/EduMate/EduMate`: `./gradlew.bat --no-daemon --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx256m -XX:MaxMetaspaceSize=256m' --project-cache-dir D:/CodeLearning/NoteRepo/.tmp/w10-e30-replay-v3/cache --init-script D:/CodeLearning/NoteRepo/.tmp/w10-e30-replay-v3/build.init.gradle test --tests '*E30StrategyMatrixIntegrationTest' --tests '*E30ManualHistoryIntegrationTest' --tests '*E30CopyHistoryIntegrationTest' --console=plain`. **31 test PASS, 0 failure/error/skipped**, log `.tmp/w10-e30-replay-v3/run.log`, XML tại `.tmp/w10-e30-replay-v3/build/test-results/test/`; server riêng đã tắt.
- Capture và đánh giá tại `.tmp/w10-e30-replay-v3/capture/` và `.tmp/w10-e30-replay-v3/result.json`: **26/27 case có artifact**, 81 lượt đọc canonical, không có artifact sai cấu trúc; thiếu `T04-MIXED-HISTORY`. Các số trong mẫu: M01 75/75, M02 73/73, M03 75/75, M04 75/75, M05 25/25, M06 234/234; legacy gồm 6 insufficient và 2 grounded trên 8 lượt. Đây là số quan sát trong corpus một phần, **không phải PASS cho các metric toàn bộ**. Matrix dùng strategy double; lượt này không bật audit DB/provider, không chứng minh M07–M09. Chưa có fixture nối cùng ba quyết định v1/legacy-valid/legacy-null qua hai REPLAN/Apply, manual-copy và Archive để capture T04; không thay thế chuỗi đó bằng dữ liệu giả tạo.
- Trước lượt thành công, một lần khởi tạo MySQL dừng do PowerShell coi stderr bình thường là lỗi; lượt khác không tìm được Python trên PATH. Script đã dùng interpreter sẵn có và khởi tạo lại datadir riêng; không tính các lượt dừng trước test là test sản phẩm.

### T06 M07 re-review - 2026-12-26

- **PASS, partial scope:** From the repository root, `powershell -NoProfile -ExecutionPolicy Bypass -File .tmp/w10-m07-run.ps1` created an isolated MySQL 8.4 server on port 15529 and ran `gradlew.bat ... test --tests '*W10ReadSideEffectIntegrationTest' --tests '*PlanningQueryIntegrationTest'`. Both tests passed with no skips. Log: `.tmp/w10-m07-review-20261226/run.log`; XML, capture and `result.json` are in that directory. Ten response pairs across both endpoints matched in HTTP status, error code and body after removing the variable requestId: anonymous, other owner, missing profile, ADMIN, and mismatched plan/revision versus nonexistent resources. The T06 test measured 16 explanation and 15 revision GETs: no SQL writes, fingerprint changes, provider/strategy interactions or loopback provider requests observed. Entity writes were not measured and remain UNKNOWN.
- **PASS:** `python -m unittest discover -s BE/EduMate/EduMate/src/test/e30 -p 'test_*.py'` (8 tests). Negative controls for status, code, body and status mismatch alone yield M07 FAIL despite incomplete coverage. These exercise the evaluator; an independent negative control through the Java comparator remains missing.
- **PASS:** `gradlew.bat --no-daemon --max-workers=1 checkstyleTest pmdTest --console=plain` reached and passed `checkstyleTest`. **FAIL:** `pmdTest` reported five findings: NPath in `E30CorpusScorer`, three duplicate literals in `E30CorpusTest`, and complexity of the existing `measured` method in `W10ReadSideEffectIntegrationTest`.
- **NOT VERIFIED:** The T06 principal/binding/error matrix remains incomplete, including invalid type/overflow/negative variants for each segment, session/revision binding variants and principals lacking roles other than ADMIN. Other T06 gaps below also remain. `T06_COMPLETE_NEGATIVE_REQUEST_MATRIX` remains open; overall M07-M09 remain NOT VERIFIED absent observed violations. Entity writes are unmeasured in this fixture.

### T06–T07 chạy bổ sung · 25/12/2026

- **T06: PASS từng phần.** MySQL portable 8.4 được khởi tạo mới và chạy riêng ở `127.0.0.1:15481/app_test`, JVM UTC, worker/trace tắt cho test side effect. Từ `BE/EduMate/EduMate`, đặt `DB_URL=jdbc:mysql://127.0.0.1:15481/app_test?allowPublicKeyRetrieval=true&useSSL=false`, `DB_USERNAME=root`, mật khẩu thử nghiệm, `JAVA_TOOL_OPTIONS=-Duser.timezone=UTC`, `W10_READ_AUDIT=true`, `W10_READ_AUDIT_EXCLUSIVE=true`, `W10_READ_AUDIT_DB_URL` bằng `DB_URL`, `W10_READ_AUDIT_SERVER_UUID` bằng `SELECT @@server_uuid` trên server riêng và JWT test cục bộ; chạy `./gradlew.bat --no-daemon --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx256m -XX:MaxMetaspaceSize=256m' --project-cache-dir D:/CodeLearning/NoteRepo/.tmp/w10-t06-current/cache --init-script D:/CodeLearning/NoteRepo/.tmp/w10-t06-current/build.init.gradle test --tests '*W10ReadSideEffectIntegrationTest' --tests '*PlanningQueryIntegrationTest' --console=plain`. **2 test PASS, 0 failure/error/skipped**; log `.tmp/w10-t06-current/run-guard.log`, XML `.tmp/w10-t06-current/build/test-results/test/`.
- Test side effect đo 11 GET explanation và 10 GET revision: **0 câu SQL ghi, 0 request tới provider loopback**, spy không ghi nhận tương tác provider và ba strategy; fingerprint bảng trước/sau khớp. Tám request âm về quyền/scope không chứa marker hoặc data; hai đối chứng riêng phát hiện được một lệnh JDBC ghi và một request loopback. GET revision với 2 và 10 phiên đều quan sát 7 SELECT. Test MockMvc còn kiểm hai trạng thái explanation, owner khác, logical ID, lịch sử và một phần OpenAPI sinh thực tế. Lượt đầu **FAIL trước nghiệp vụ** do thiếu ba biến khai báo guard server riêng; XML `.tmp/w10-t06-current/first-xml`, log `run.log`; lượt đủ guard PASS như trên. MySQL riêng đã tắt.
- **T06 chưa đủ bằng chứng toàn bộ:** chưa đối chiếu hết các hàng D4, mọi tổ hợp allocation ID/logical ID, stale, sai tuần và version header với snapshot khác, cũng như toàn bộ schema/ví dụ OpenAPI. Mẫu side effect trên không chứng minh toàn bộ M07–M09.
- **T07: PASS từng phần.** Từ `FE`, `npm.cmd test -- --maxWorkers=2`: sau bổ sung fixture và assertion marker, **37 file/333 test PASS**, log `.tmp/w10-t06-current/t07-full.log`. Lệnh tập trung `npm.cmd test -- --maxWorkers=2 src/views/__tests__/PlannerFallback.spec.ts src/views/WeeklyCalendarPagination.spec.ts`: **43 test PASS**, log `.tmp/w10-t06-current/t07-focused.log`. Planner kiểm hiển thị text trả từ API giả và không hiển thị ba marker `rawText`, `rationale`, `reasonFacts`; Calendar kiểm không hiển thị marker trước và trong khi popup đang tải. Test view dùng API giả lập, không phải E2E. Các test hiện có kiểm hợp đồng parser, lỗi/retry, text HTML, response cũ, đổi tuần/logout/Apply và summary sai kiểu hoặc quá 100 từ. Có cảnh báo Vue về route/router-link trong test, không có test lỗi.
- **T07 chưa đủ bằng chứng toàn bộ:** fixture marker chưa kiểm Calendar sau một response thành công; chưa chứng minh mọi tổ hợp envelope, header, ID, nhánh null, yếu tố F10 và parser cũ đọc DTO mới theo ma trận. Không kết luận toàn T07 PASS.

### T01–T05 chạy bổ sung · 25/12/2026

- **T01–T02: PASS từng phần.** Từ `BE/EduMate/EduMate`, với MySQL portable cô lập `127.0.0.1:15471/app_test`, `DB_USERNAME=root`, mật khẩu thử nghiệm riêng và `JAVA_TOOL_OPTIONS=-Duser.timezone=UTC`, chạy `./gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/CodeLearning/NoteRepo/.tmp/w10-t01-t02/cache --init-script D:/CodeLearning/NoteRepo/.tmp/w10-t01-t02/extra.init.gradle test --tests '*ReasonFactsWriterTest' --tests '*ReasonFactsReaderTest' --tests '*T01BoundaryExtraTest' --tests '*E30StrategyMatrixIntegrationTest' --tests '*ReplanRunApiIntegrationTest' --tests '*PlanningWorkerRaceIntegrationTest' --console=plain`: **139 lượt PASS, 0 failure/error/skipped**, có lượt nested/kế thừa lặp nên không phải 139 kịch bản độc lập. Log `.tmp/w10-t01-t02/utc2.log`, XML `.tmp/w10-t01-t02/utc-xml`; test biên tạm tại `.tmp/w10-t01-t02/extra/com/uit/se/doan2/edumate/planning/service/T01BoundaryExtraTest.java`. Hai test bổ sung kiểm 19:00–20:00/hạn 22:00, bằng hạn và lệch ±30 giây, qua ngày, mốc buổi 04:59/05:00, 11:59/12:00, 17:59/18:00, ANY/null và thiếu hạn. Sáu test reader/writer hiện có gồm DST overlap; matrix 20 lượt dùng strategy double, cùng các test worker/API, race và W9. Không suy các lượt lặp hoặc strategy double thành kiểm chứng provider bên ngoài.
- **T01–T02 chưa đầy đủ:** còn thiếu kiểm sai/thiếu từng khóa và overflow, round-trip DB, sao chép sau đổi zone, DST theo từng writer, cùng mọi tổ hợp identity/provenance và partial-capacity theo strategy. Lượt đầu không khởi tạo vì PowerShell không truyền mật khẩu rỗng; lượt JVM +07 có 4 assertion failure từ hai ca preflight chạy lặp, trong khi kế hoạch yêu cầu UTC; cả hai ca PASS ở lượt UTC, nguyên nhân khác biệt chưa xác minh. Lượt UTC đầu không compile vì BOM trong test tạm; lượt UTC sau đã bỏ BOM và PASS. Log/XML các lượt trước nằm trong `.tmp/w10-t01-t02/`.
- **T03–T04: PASS từng phần.** Từ `BE/EduMate/EduMate`, với MySQL portable cô lập `127.0.0.1:15441/app_test`, tài khoản thử nghiệm, chạy `./gradlew.bat --no-daemon --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx256m -XX:MaxMetaspaceSize=256m' --project-cache-dir D:/CodeLearning/NoteRepo/.tmp-w10-t03-t05/cache --init-script "$env:TEMP/w10-t03-t05-check/isolated.init.gradle" test --tests '*E30ManualHistoryIntegrationTest' --tests '*ManualIdempotencyIntegrationTest.successiveManualDraftsKeepDecisionAndUseActualParentAtApply' --tests '*ArchivePreparationIntegrationTest.preparesAllWeeksAndAppliesAtomicallyWithReplay' --console=plain`: **4 test PASS, 0 failure/error/skipped**. XML `%TEMP%/w10-t03-t05-check/xml-success`, log `%TEMP%/w10-t03-t05-check/integration-second.log`; build/cache tạm đã xóa. Test kiểm các lát cắt manual history, đổi task, sao chép theo draft cha và archive/apply/replay. Lượt đầu không khởi tạo do thiếu `DB_PASSWORD`, log `integration.log`, XML `xml-first`; chạy lại thành công sau khi cấu hình DB thử nghiệm.
- **T03–T04 chưa đầy đủ:** các fixture chạy lại không bao phủ đầy đủ cả ba nguồn, chuỗi hai REPLAN/Apply rồi Archive với mọi tổ hợp legacy/v1/mixed, các nhánh busy/fingerprint và DST. Không kết luận toàn bộ T03 hay T04 PASS.
- **T05: PASS từng phần.** Từ gốc repo, `$dir = Join-Path $env:TEMP 'w10-t03-t05-check'; & javac -encoding UTF-8 -d $dir 'BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ExplanationRenderer.java' (Join-Path $dir 'W10T05Probe.java'); & java -cp $dir W10T05Probe`: probe độc lập tại `%TEMP%/w10-t03-t05-check/W10T05Probe.java` kiểm **100 tổ hợp** decision, hạn lệch −120/−30/0/+30/+120 giây và trạng thái preference; text 23–39 từ, 1–2 dấu chấm, số factor, deadline/instant/phút và factor preference khớp assertion. Lượt compile đầu lỗi BOM trong probe, đã bỏ BOM và chạy lại PASS. Probe đếm dấu chấm, chưa xác minh nội dung câu chính xác, các biên 19/20/60/61 từ, 0/1/2/3 câu, Unicode và dấu câu có chủ đích, so sánh provider, importance hay thứ tự task; toàn bộ T05 chưa được xác nhận.
- Hai MySQL thử nghiệm đã được tắt. Đây là các lượt test tập trung, không phải gate đầy đủ mới và không thay thế đánh giá T10/E30.

### T08 bổ sung · 25/12/2026

- **PASS trong fixture được kiểm:** Từ gốc repo chạy `$env:NODE_PATH="$env:TEMP/edumate-playwright/node_modules"; node "$env:TEMP/w10-t08-current/run.cjs"` (exit 0). Chrome headless 1366×900 và 375×900; Vite `127.0.0.1:15392`, backend JAR gate cuối `19391`, MySQL portable `15391/w10_t08_test` tạo riêng, tài khoản và dữ liệu mô phỏng. Script và kết quả: `%TEMP%/w10-t08-current/run.cjs`, `%TEMP%/w10-t08-current/evidence/result.json`; ảnh cùng thư mục. Backend dùng JAR gate trước, FE dùng source hiện tại; không suy kết quả này là gate mới cho toàn bộ W10.
- Plan 3/revision 6 có hai phiên: Planner và Calendar hiển thị đúng `weeklyStrategySummary` lấy từ GET revision. Trước khi mở popup ghi nhận 0 GET explanation trên mỗi màn hình; mỗi lần mở được đo ở Planner và Calendar desktop/mobile gửi đúng 1 GET cho plan 3/revision 6/session 6, HTTP 200. Chỉ ghi nhận một request ghi từ browser là POST Apply có xác nhận; thao tác seed/manual qua API của harness không nằm trong thống kê browser.
- PASS luồng Planner → popup → Apply → Calendar; Tab/Shift+Tab trong popup, Escape và trả focus, giữ thay đổi ghim chưa lưu, overflow ngang trang đo được 0 tại hai viewport. Sau manual thêm phiên, revision 7 giữ logical ID 6; Calendar hiển thị summary theo DTO revision 7 và request explanation đúng revision/ID, text và factors khớp revision 6. Tuần khác plan 4/revision 10 kiểm mở hai đầu tuần; revision 8 kiểm summary Planner. Retry tiêm 500 một lần rồi GET thật 200; thiếu xác thực 401, ID thiếu và owner khác 404. Ảnh `planner-mobile.png` và `calendar-desktop.png` đã được xem trực tiếp; ảnh chứa tên tài khoản mô phỏng.
- **Thiếu chứng cứ:** Không tạo lại fixture null/sai JSON ở lượt này; UI thiếu chứng cứ và JSON sai đã được ghi ở lượt trước bên dưới. Chưa chạy trên thiết bị vật lý. Không đo SQL/provider trong lượt browser; bằng chứng T06 được báo riêng. Mobile tại 375 px không tràn ngang trang nhưng tiêu đề “Các phiên đề xuất” bị xuống nhiều dòng; đây là quan sát trình bày, chưa đánh giá theo ngưỡng layout riêng. Kết quả mới và cũ chứng minh các lát cắt đã nêu, không suy mọi tổ hợp trạng thái T08.

### Gate cuối và migration · 25/12/2026

- **Gate đầy đủ cuối sau bổ sung test T09: PASS.** Từ `BE/EduMate/EduMate`, `./gradlew.bat --no-daemon --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx256m -XX:MaxMetaspaceSize=256m' --project-cache-dir D:/w10-portable-8413/cache --init-script D:/w10-portable-8413/gate.init.gradle clean check bootJar --console=plain`, MySQL Community Windows portable 8.4.13.1 (SQL 8.4.13), datadir riêng, `127.0.0.1:13352/app_test`, UTC và JWT test cục bộ: 692 test, 0 failure/error, 14 skipped trong 106 XML; `check` và bootJar PASS. Log `D:/w10-portable-8413/gate.log`, XML `D:/w10-portable-8413/build/test-results/test/`. JAR `D:/w10-portable-8413/build/libs/EduMate-0.0.1-SNAPSHOT.jar` SHA-256 `D4A13157AE7710FE1AF74F5E2A609F1E0E2D145370649DC5EF26F8D5D169D21B` trùng JAR dùng cho T08. Server cô lập đã được tắt sau gate. Đây là cách khắc phục cho lượt chạy này, không chứng minh Docker đã hồi phục; không suy toàn E30 hoặc M11 từ gate.
- **Gate Docker trước đó: NOT COMPLETE / BLOCKED.** Từ `BE/EduMate/EduMate`, `./gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-tied-full-cache --init-script D:/w10-tied-full.init.gradle clean check bootJar --console=plain`, MySQL `127.0.0.1:13351/app_test`, UTC, JWT test cục bộ. `clean`, compile, `checkstyleTest` và `bootJar` hoàn tất, nhưng worker test chờ MySQL handshake; theo chẩn đoán, các cổng MySQL mở nhưng không trả greeting và lệnh điều khiển Docker cũng treo. Tiến trình Gradle đã dừng bằng Ctrl+C, nên `test`/`check` không hoàn tất; log `%TEMP%/w10-tied-full-gate.log`. Không coi lượt này là PASS; lượt portable sau đó ghi ở trên.
- **T09 GET summary đồng hạng: PASS từng phần.** Từ `BE/EduMate/EduMate`, `./gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-matrix-review-cache --init-script D:/w10-matrix-review.init.gradle test --tests '*E30CopyHistoryIntegrationTest.tiedDayAndTaskSummaryMatchesExactRevisionGet' checkstyleTest pmdTest --console=plain`, MySQL `13349/edumate_test`, UTC: 1 test, 0 failure/error/skipped, quality PASS; log `%TEMP%/w10-tied-summary.log`, XML `D:/w10-matrix-review-build/test-results/test/TEST-com.uit.se.doan2.edumate.E30CopyHistoryIntegrationTest.xml`. Fixture hai task và hai ngày đồng hạng 60 phút, facts null; GET revision đối chiếu summary chính xác 120 phút, hai ngày và hai task đồng hạng, không có claim deadline. Một fixture không chứng minh toàn T09 và không cộng vào mẫu M06 0/180.
- **Gate đầy đủ trước bổ sung test T09: PASS.** Từ `BE/EduMate/EduMate`, `./gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-m06-cache --init-script D:/w10-m06.init.gradle clean check bootJar --console=plain`, MySQL 8.4 `127.0.0.1:13349/app_test` tạo mới, JVM UTC, JWT test cục bộ, không bật E30_CAPTURE: 691 test, 0 failure/error, 14 skipped trong 106 XML; PMD, Checkstyle, JaCoCo và bootJar PASS. Log `%TEMP%/w10-m06-final-gate.log`, XML `D:/w10-m06-build/test-results/test/`. So với gate 687, thêm bốn invocation legacy NULL, INCOMPLETE, MISMATCH và VALID, không mất test, tên và số skip không đổi. JAR `D:/w10-m06-build/libs/EduMate-0.0.1-SNAPSHOT.jar` SHA-256 `D4A13157AE7710FE1AF74F5E2A609F1E0E2D145370649DC5EF26F8D5D169D21B` trùng JAR dùng cho T08. Không suy toàn bộ E30 hoặc AC từ gate.
- **Backend gate sau native GENERATE và manual: PASS.** Từ `BE/EduMate/EduMate`, `./gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-combined-cache --init-script D:/w10-combined.init.gradle clean check bootJar --console=plain`, MySQL 8.4 `127.0.0.1:13349/app_test` tạo mới, UTC: 687 test, 0 failure/error, 14 skipped trong 106 XML; PMD, Checkstyle, JaCoCo và bootJar PASS. Log `%TEMP%/w10-combined-final.log`, XML `D:/w10-combined-build/test-results/test/`. So với 677, thêm một test manual và chín invocation native do ba strategy chạy ở ba lớp kế thừa; không cộng thành chín mẫu độc lập. So baseline 673 thêm 14 invocation, không mất test, 14 skip không đổi; `%TEMP%/w10-combined-discovery.txt`. JAR SHA-256 `D4A13157AE7710FE1AF74F5E2A609F1E0E2D145370649DC5EF26F8D5D169D21B` không đổi.
- **Legacy M10: PASS từng phần.** `./gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-matrix-review-cache --init-script D:/w10-matrix-review.init.gradle test --tests '*E30CopyHistoryIntegrationTest.legacyCorpusOriginAndManualCopy' checkstyleTest pmdTest --console=plain`, MySQL `13349/edumate_test`, UTC: 4 test, 0 failure/error/skipped, quality PASS. Log `%TEMP%/w10-legacy-corpus-final.log`, XML `D:/w10-matrix-review-build/test-results/test/TEST-com.uit.se.doan2.edumate.E30CopyHistoryIntegrationTest.xml`. Tám GET gồm sáu insufficient với null, thiếu deadline hoặc sai phút ở gốc và bản sao; hai grounded hợp lệ là gốc và bản sao với oracle đối chiếu. Fixture mô phỏng qua một vòng manual, chưa bao gồm Archive, DST hoặc nhiều vòng; không suy toàn M10. Lượt đầu test 4/4 PASS nhưng quality FAIL, đã sửa và chạy lại.
- **M06 ledger: PASS từng phần.** Từ `BE/EduMate/EduMate`, `gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-m06-cache --init-script D:/w10-m06.init.gradle test --tests '*E30StrategyMatrixIntegrationTest' checkstyleTest pmdTest --continue --console=plain`, MySQL `13349/app_test`, UTC: 20 test, 0 failure/error/skipped, quality PASS; log `%TEMP%/w10-m06-focused.log`, XML `%TEMP%/w10-m06-focused-xml`, ledger `%TEMP%/w10-m06-ledger-20261225`. Trong fixture matrix một ngày UTC và provider double, 0/180 mệnh đề thiếu căn cứ: 100 mệnh đề trong 50 explanation và 80 trong 20 summary; kiểm text/factor, provenance v1 và facts với allocation, deadline fixture. Chưa có mệnh đề top/tie, manual, legacy hay toàn corpus; M06 toàn bộ vẫn NOT VERIFIED.
- **D6 oracle unit bổ sung: PASS có giới hạn.** Trong XML gate cuối, `E30IndependentEvidenceTest` 2/2 và `WeeklyStrategyRendererTest` 3/3 PASS, 0 skipped. Fixture unit độc lập so summary chính xác cho 5 phiên trên 3 ngày, tổng 240 phút, ngày 120 phút và task dẫn 150 phút trong 3 phiên; kiểm ngưỡng hạn và bỏ claim khi thiếu bằng chứng. Facts được dựng trực tiếp, không cộng vào mẫu ledger 0/180 và không chứng minh T09 GET/số query. Test tie hiện chỉ kiểm sự hiện diện, chưa là oracle chính xác toàn bộ con số.
- **Native GENERATE và manual history tập trung: PASS từng phần.** Từ `BE/EduMate/EduMate`, `./gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-combined-cache --init-script D:/w10-combined.init.gradle test --tests '*E30ManualHistoryIntegrationTest.manualSameSlotPatchPreservesDecisionButTaskReplacementCreatesNewOne' --tests '*PlanningWorkerRaceIntegrationTest.generateNative*' checkstyleTest pmdTest --continue --console=plain`, MySQL 8.4 `13349/app_test`, JVM UTC, JWT test cục bộ: 4 test, 0 failure/error/skipped; Checkstyle và PMD test PASS. Log `%TEMP%/w10-combined-focused-3.log`, XML `%TEMP%/w10-combined-focused-xml`. Ba ca GENERATE dùng strategy WORKFLOW, SINGLE_AGENT, MULTI_AGENT thực và provider scripted/loopback, mỗi ca tạo hai allocation AI khác task và đọc GET với oracle độc lập; không phải gọi provider bên ngoài. Ca manual `manualSameSlotPatchPreservesDecisionButTaskReplacementCreatesNewOne` kiểm ADD nguồn MANUAL, đổi deadline và preference rồi PATCH cùng task/slot giữ ID, facts và giải thích lịch sử; `originRevisionId` trong JSON v1 trỏ revision gốc, cột origin legacy null. EDIT đổi task cùng slot tạo ID mới, `MANUAL_REPLACE`, facts deadline mới và factor deadline 9810 phút cùng buổi tối lúc 21h Asia/Ho_Chi_Minh; bản cũ vẫn đọc được, audit count 0. Hai lượt focused trước FAIL do oracle test kỳ vọng sai cột origin và thiếu factor buổi tối, đã sửa; log `%TEMP%/w10-combined-focused.log` và `%TEMP%/w10-combined-focused-2.log`. Fixture manual đơn không chứng minh toàn bộ T03; E30 toàn corpus vẫn NOT VERIFIED.
- **Backend gate sau matrix, trước native và legacy: PASS.** Từ `BE/EduMate/EduMate`, `./gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-matrix-full-cache --init-script D:/w10-matrix-full.init.gradle clean check bootJar --console=plain`, JVM UTC, JWT test cục bộ, MySQL 8.4 mới `127.0.0.1:13350/app_test`: 677 test, 0 failure/error, 14 skipped trong 106 XML; `check`, PMD, Checkstyle, JaCoCo và bootJar PASS. Log `%TEMP%/w10-matrix-full-gate-final.log`, XML `D:/w10-matrix-full-build/test-results/test/`. JAR `D:/w10-matrix-full-build/libs/EduMate-0.0.1-SNAPSHOT.jar` SHA-256 `D4A13157AE7710FE1AF74F5E2A609F1E0E2D145370649DC5EF26F8D5D169D21B`, trùng JAR đã dùng ở T08; bổ sung sau đó chỉ ở test. Container đầu gặp `io_setup EAGAIN`; container mới tắt native AIO. Lượt gate đầu dừng ở `clean` để bổ sung JWT test; kết quả trên là lượt hoàn tất. Không suy ra toàn bộ E30 hay AC từ gate.
- **T10 matrix mở rộng: PASS từng phần.** Từ `BE/EduMate/EduMate`, `./gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-matrix-review-cache --init-script D:/w10-matrix-review.init.gradle test --tests '*E30StrategyMatrixIntegrationTest' --console=plain`, MySQL `13349/edumate_test` cô lập, JVM UTC: 20 test, 0 failure/error/skipped; XML `D:/w10-matrix-review-build/test-results/test/TEST-com.uit.se.doan2.edumate.E30StrategyMatrixIntegrationTest.xml`, log `%TEMP%/w10-matrix-review-final3.log`. `checkstyleTest pmdTest` PASS, log `%TEMP%/w10-matrix-style-final.log`. Theo kiểm tra fixture và handoff, 50 lượt đọc allocation gồm 30 quyết định gốc và 20 bản sao khớp oracle về text, một factor, độ dài 20–60 từ và một câu; thêm 20 lượt đọc bản gốc đối chiếu 20/20 cặp original/copy về tuple, status, text và factors; summary khớp oracle 20/20 trong fixture một task, UTC, hạn xa. Fixture dùng provider double; chưa đủ mọi writer, legacy, UNKNOWN hay corpus mệnh đề nguyên tử. Đây là lát cắt, không chứng minh E30 toàn bộ. Các lượt trước gồm một lượt guard chặn tên schema, một lượt 20 test FAIL do cast fixture, rồi các lượt test PASS nhưng style FAIL; đã sửa và chạy lại như trên.
- **Backend gate sau đối chứng T10, trước bổ sung matrix: PASS.** Từ `BE/EduMate/EduMate`, `gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-e30-controls-cache --init-script D:/w10-e30-controls.init.gradle clean check bootJar --console=plain`, MySQL 8.4 `127.0.0.1:13349/app_test` mới, JVM UTC: 677 test, 0 failure/error, 14 skipped; PMD, Checkstyle, JaCoCo và bootJar PASS. Log `%TEMP%/w10-e30-final-gate.log`, XML `D:/w10-e30-controls-build/test-results/test/`. So với baseline 673, thêm 4 test, không mất test, số skip không đổi; `%TEMP%/w10-e30-discovery-comparison.txt`. JAR SHA-256 vẫn `D4A13157AE7710FE1AF74F5E2A609F1E0E2D145370649DC5EF26F8D5D169D21B`. Bổ sung test matrix tiếp theo chưa nằm trong snapshot này; gate sau matrix ghi ở trên.
- **T10 đối chứng âm: PASS trong phạm vi fixture.** Từ `BE/EduMate/EduMate`, `gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-e30-controls-cache --init-script D:/w10-e30-controls.init.gradle test --tests '*E30CopyHistoryIntegrationTest' --tests '*E30NegativeControlMetricsTest' checkstyleTest pmdTest --continue --console=plain`, MySQL 8.4 cô lập `13349/app_test`, UTC: 5 test PASS, 0 failure, 0 skipped; Checkstyle và PMD test PASS. XML `%TEMP%/w10-e30-controls-xml`, log `%TEMP%/w10-e30-controls-3.log`. `missingNewFactsRemainsNewAndFailsCoverageWithoutChangingSchedule` xác định N từ đường GENERATE độc lập với facts, cố ý đặt facts null và kiểm HTTP 200 `INSUFFICIENT_EVIDENCE`: M02 đối chứng 0/1, FAIL như kỳ vọng. `corruptedCopyFailsHistoryWhileOriginalAndScheduleStayIntact` làm hỏng một bản sao: bản gốc grounded, bản sao insufficient, M05 đối chứng 0/1, FAIL như kỳ vọng. `corruptedLegacyIsCountedAsInsufficientWithoutChangingSchedule` làm sai số phút của một legacy grounded: M10 báo thiếu 1/1 trong fixture. Ba fixture cố ý làm hỏng được tách khỏi corpus; lịch đối chiếu không đổi. `emptyOrIncompleteEvidenceCannotPassAndCounterexampleWins` kiểm tập rỗng và thiếu strategy là NOT VERIFIED, phản ví dụ cùng thiếu strategy là FAIL. Utility chỉ mô hình kiểm quy tắc, không phải E30 scorer đầy đủ. Lượt đầu FAIL vì fixture legacy thiếu trường, lượt hai test PASS nhưng `pmdTest` FAIL do SQL literal; đã sửa và chạy lượt thứ ba như trên. E30 tổng thể vẫn **NOT VERIFIED**.
- **Backend gate sau bổ sung test T04: PASS.** Từ `BE/EduMate/EduMate`, `gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-chain-cache --init-script D:/w10-chain.init.gradle clean check bootJar --console=plain`, MySQL 8.4 `127.0.0.1:13329/app_test` mới, JVM UTC: 673 test, 0 failure/error, 14 skipped; PMD, Checkstyle, JaCoCo và bootJar PASS. Log `%TEMP%/w10-chain-final.log`, XML `D:/w10-chain-build/test-results/test/`; tập tên test và skip không đổi so với baseline `%TEMP%/w10-chain-discovery-comparison.txt`. JAR `D:/w10-chain-build/libs/EduMate-0.0.1-SNAPSHOT.jar` có SHA-256 `D4A13157AE7710FE1AF74F5E2A609F1E0E2D145370649DC5EF26F8D5D169D21B`, giống JAR dùng cho T08; thay đổi sau gate trước chỉ ở test.
- **T04 chuỗi mở rộng PASS từng phần.** Một fixture RULE_BASED giữ audit và facts qua hai REPLAN/Apply, thêm allocation course khác, rồi archive prepare/apply/replay; đối chiếu raw/effective origin, số audit, source/facts, status/text/factors của explanation cũ và mới, và không tạo revision trùng khi replay. Hai lượt focused đầu FAIL do thiếu cờ cấu hình archive test, lượt sửa PASS; log `%TEMP%/w10-chain-focused.log`, `%TEMP%/w10-chain-focused-2.log`, `%TEMP%/w10-chain-focused-3.log`. Không coi một fixture này là toàn bộ T04.
- **Backend gate trước bổ sung test: PASS.** Từ `BE/EduMate/EduMate`, `./gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-final-gate-cache --init-script D:/w10-final-gate.init.gradle clean check bootJar --console=plain`; MySQL 8.4 cô lập `127.0.0.1:13343/app_test`, JVM UTC, JWT test cục bộ. 673 test, 0 failure, 14 skipped; PMD, Checkstyle, JaCoCo và bootJar PASS. Log `%TEMP%/w10-final-verified.log`. Không suy ra toàn bộ acceptance từ gate này.
- **T06/T09 PASS từng phần trên source freeze:** lệnh T06 bên dưới chạy lại, log `%TEMP%/edumate-w10-t06-frozen.log`, XML `D:/w10-t06-build/test-results/test/TEST-com.uit.se.doan2.edumate.W10ReadSideEffectIntegrationTest.xml`: 1 test, 0 failure, 0 skipped; 11 GET explanation và 10 GET revision, 8 request âm tính; 0 SQL ghi và 0 tương tác provider; 7 SELECT ở cả mẫu 2 và 10 phiên. Giới hạn mẫu và phạm vi khác vẫn như bên dưới.
- **M07–M09, lát cắt T06:** 0/8 request âm tính lộ dữ liệu theo kiểm tra status/body; trên 11 GET explanation, M08 0/11 tương tác provider/strategy và M09 0/11 request có SQL ghi. Trên 10 GET revision đo riêng, các số tương ứng là 0/10 và 0/10. Hàm đo xóa spy và kiểm SQL cùng `verifyNoInteractions` cho từng request; đây là mẫu cô lập, không phải kết quả toàn corpus.
- **T08 browser trên JAR cuối: PASS từng phần.** `$env:NODE_PATH="$env:TEMP/edumate-playwright/node_modules"; node "$env:TEMP/w10-browser-final-15182.cjs"`, Vite do người dùng mở `15182`, backend test `18281`, Chrome headless 1366×900 và 375×900: log `%TEMP%/w10-browser-final-run4.log`, kết quả và ảnh `%TEMP%/w10-browser-final-evidence/`. Plan 16 revision 18 đi Planner → Apply → Calendar; 200, Tab/Shift+Tab, Escape và focus, không tràn ngang đo được, giữ ghim chưa lưu. Manual thêm phiên khác tạo active revision 19; cùng logical ID 33, response text/factors hai revision khớp qua API và Calendar hiển thị text trước/sau, request mới khớp revision 19/ID 33. Retry tiêm 500 rồi 200 thật; null/sai JSON được tạo trực tiếp trong DB test trả insufficient, thiếu auth 401, thiếu session/chủ khác 404. Tuần khác plan 17/revision 20 mở trên mobile; Network chỉ ghi POST Apply khi xem từ browser. Các lượt trước gồm timeout do runner giả định sai manual edit active tạo draft, fixture thứ Hai bị từ chối và một lượt Apply chờ cố định không thấy active kịp; lượt cuối polling và hoàn thành. Không kết luận toàn bộ T08.
- **T08 bổ sung PASS từng phần:** `$env:NODE_PATH="$env:TEMP/edumate-playwright/node_modules"; node "$env:TEMP/w10-browser-extra.cjs"`, log `%TEMP%/w10-browser-extra.log`, kết quả `%TEMP%/w10-browser-extra-evidence/result.json`. Calendar kiểm summary hiển thị bằng DTO tương ứng trước/sau revision 21→22 của plan 18 và giải thích cùng logical ID 38; response sau khớp revision/ID. Trên tuần tương lai 28/12/2026, hai phiên hiện có được dời hợp lệ qua API manual đến thứ Hai và Chủ nhật; Planner mobile đọc giải thích 200 ở cả hai ngày cùng revision 25. Kết quả không chứng minh mọi trạng thái hoặc mọi thiết bị vật lý.
- **Migration PASS có giới hạn:** `./gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-upgrade-check-cache --init-script D:/w10-upgrade-check.init.gradle test --tests '*W9FlywayUpgradeTest' --console=plain`, MySQL 8.4 cô lập `13329/w9_flyway_upgrade`, UTC: 1 test PASS từ V14 đến V16, XML `D:/w10-upgrade-check-build/test-results/test/TEST-com.uit.se.doan2.edumate.W9FlywayUpgradeTest.xml`, log `%TEMP%/w10-upgrade-flyway.log`. Probe `D:/W10UpgradeProbe.java` trên `13329/w10_v16_upgrade` từ V15 đến V16: hai allocation có facts null/JSON và một audit giữ các cột được chọn, ba cột mới null, Flyway validate PASS; log `%TEMP%/w10-v15-v16-probe.log`. Không bao phủ mọi fixture. W9 legacy replay **NOT RUN** vì endpoint cố định 13337 đang được W9 sử dụng.

### Gate và browser snapshot trước bản cuối · 25/12/2026

- **Backend gate lịch sử: FAIL.** `gradlew.bat --no-daemon --max-workers=2 -I D:/w10-final-gate.init.gradle --project-cache-dir D:/w10-final-gate-cache clean check bootJar`, JVM UTC và MySQL test riêng: 673 test, 0 failure, 14 skipped; Checkstyle và bootJar PASS, `pmdMain` FAIL 29 vi phạm. Log `%TEMP%/w10-final-fresh.log`, XML `%TEMP%/w10-final-gate-673-xml`. Gate cuối đã chạy lại và PASS như trên.
- **Backend gate sau sửa PMD, lịch sử: FAIL.** `gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-final-gate-cache --init-script D:/w10-final-gate.init.gradle clean check bootJar --console=plain`, JVM UTC: 673 test, 2 failure, 14 skipped; log `%TEMP%/w10-final-post-pmd.log`. Hai test `E30IndependentEvidenceTest.rejectsIndependentMutationsEvenWhenOriginalAndCopyMatch` và `ReasonFactsReaderTest.validatesOriginalAndRendersMatchedFactors` thất bại do fixture JSON bị sửa nhầm theo handoff backend; đã khôi phục và gate cuối PASS.
- **T08 replay trước bản cuối: FAIL/BLOCKED.** `$env:NODE_PATH="$env:TEMP/edumate-playwright/node_modules"; node "$env:TEMP/w10-browser-final.cjs"`: lượt đầu fetch lỗi khi backend chưa sẵn sàng; lượt sau timeout chờ heading Planner do Vite thiếu proxy. Log `%TEMP%/w10-browser-prefinal-run.log`. Lệnh dừng instance Vite và lệnh tạo instance riêng bị automatic approval review từ chối `blocked by policy`; người dùng sau đó mở Vite đúng proxy và các lượt cuối chạy như trên. Không suy lỗi sản phẩm từ cấu hình này.

### T11 · Đánh giá người đọc · 27/12/2026

**COMPLETED_WITH_LIMITATIONS.** [Hai phiếu và kết quả M11](t11/ket-qua.md) ghi nguyên văn phản hồi, điểm theo nhóm, tỷ lệ hoàn thành và đề xuất UX. User 001 (người phát triển) chấm 6/10 mẫu, Hikari (độc lập) chấm 5/10. Gộp 11/20 lượt có đủ điểm (55%), độ rõ 39/11 = 3,55 và hữu ích 37/11 = 3,36 trên thang 5. Có 8/20 lượt vừa điền diễn giải vừa chấm đủ (40%). Không điền thay điểm thiếu.

**PASS** khi đối chiếu bản chép với bốn trang PDF và kiểm tra số học. Trạng thái này chỉ áp dụng cho kiểm tra tài liệu. Không chạy lại kiểm thử ứng dụng. Lệnh kiểm tổng từ thư mục note W10 trong PowerShell

```powershell
$rows = Get-Content -Encoding utf8 t11/ket-qua.md | Where-Object { $_ -match '^\| \d{2} \|' }
foreach ($col in 3,4) {
    $rows | ForEach-Object { ($_ -split '\|')[$col].Trim() } | Where-Object { $_ -match '^[1-5]$' } | Measure-Object -Sum -Average
}
```


### Frontend và browser · 25/12/2026

| Kiểm tra | Trạng thái | Lệnh và bằng chứng |
| --- | --- | --- |
| T07 parser, panel, view và hồi quy | PASS từng phần | Từ gốc repo, `npm.cmd --prefix FE test -- --maxWorkers=2` **PASS** 37 file/332 test; `npm.cmd --prefix FE run build` **PASS**. Log `%TEMP%/w10-ui-replay-limited.log` và `%TEMP%/w10-ui-replay-build.log`. Sau thêm test A trả muộn khi B đang tải, test panel tập trung PASS 14/14. Lượt full không giới hạn worker trước đó **FAIL** 3 test app shell/auth do timeout 15 giây khi các gate backend chạy đồng thời, 329/332 test PASS; không tăng timeout để chạy lại. Test còn bao phủ parser envelope/ID/factor/thời gian, summary tối đa 100 từ, lỗi HTTP và retry, timeout, hủy, Escape/focus và text HTML. Planner test đổi tuần/logout/mở Apply; Calendar test đổi tuần/logout. Các test view dùng API giả lập. Chưa kiểm riêng đầy đủ mọi tổ hợp T07. |
| T08 luồng chính | PASS từng phần | `$env:NODE_PATH="$env:TEMP/edumate-playwright/node_modules"; node "$env:TEMP/w10-browser.cjs"`. Chrome headless, viewport mô phỏng 1366×900 và 375×900. Fixture đăng ký tài khoản, profile, course, task mô phỏng và GENERATE qua API thật; lượt cuối plan 9/revision 9 có 2 phiên, mở Planner → giải thích → Apply → Calendar → giải thích. GET trả 200; Tab/Shift+Tab trong popup, Escape trả focus; không tràn ngang trang đo được. Khi form chỉnh sửa có thay đổi ghim chưa lưu, mở/đóng lý do vẫn giữ thay đổi và ghi rõ giờ đã lưu. |
| T08 kiểm tra khác | PASS từng phần | Cùng lệnh: tuần sau plan 10/revision 10 hiển thị summary và giải thích riêng ở mobile; thiếu session và thiếu xác thực lần lượt 404/401, chủ khác 404. Cố ý đặt `reason_facts` null ở một allocation mô phỏng trong schema cô lập: API/UI trả thiếu dữ kiện. Thay tiếp bằng JSON v1 không đầy đủ: API trả `INSUFFICIENT_EVIDENCE`, text null và factors rỗng. Retry: một HTTP 500 được intercept có chủ ý, lần thử lại đến API thật trả 200. Cần phân biệt phép tiêm lỗi và fixture sửa trực tiếp với luồng ghi bình thường. |
| T08 Network | PASS có giới hạn | Trong các lượt mở/xem lý do browser không gửi request ghi; request ghi duy nhất do browser ghi nhận là POST Apply được yêu cầu. Chưa thu SQL trace hoặc spy provider cho từng request. |
| T08 còn lại tại lượt browser cũ | NOT RUN khi đó | Hai đầu tuần và hai revision được kiểm thêm ở lượt bổ sung bên trên. Chưa kiểm mọi trạng thái lỗi trên API thật, mobile vật lý, toàn bộ kiểm thử tiếp cận hoặc điều tra DB/provider side effects cho từng request browser. |
| T06 side effects và scope | PASS từng phần | Test `W10ReadSideEffectIntegrationTest` chạy với MySQL 8.4 riêng `127.0.0.1:13348/app_test`, UTC, worker/trace tắt. Lệnh và số đếm tại đoạn bên dưới. Tập đo gồm GET revision 10 và GET explanation 11; 8 request âm bảo mật đúng status và `data:null`, không chứa marker dữ kiện; quan sát 0 SQL ghi và 0 tương tác provider cùng ba strategy spy trên 21 request. Đối chứng ghi JDBC bên ngoài tập đo được phát hiện. Đây không chứng minh mọi ca T06 hoặc toàn bộ M07–M09. |
| T09 số truy vấn | PASS từng phần | Cùng test và general log: GET cùng revision với 2 rồi 10 phiên đều quan sát 7 SELECT, gồm filter. Tám dòng thêm vào là legacy đủ căn cứ, được seed ngoài request. Không kết luận cho mọi loại facts, số phiên hoặc nội dung summary; kiểm tra T09 còn lại chưa đủ. |
| Backend T01–T05, phần còn lại T09, T12 tại thời điểm cũ | NOT RUN khi đó | Gate cuối đã chạy như trên; không suy đủ từng kịch bản từ browser hoặc từ số test tổng. |
| T10 E30 trước gate UTC | NOT VERIFIED khi đó | Replay trước gate UTC trên 20 tổ hợp strategy/mode/outcome có 50 lượt đọc allocation (30 mới, 20 bản sao); oracle đối chiếu 50/50, thêm một mẫu manual và kiểm copy history. Lệnh và giới hạn bên dưới. Chưa đủ toàn bộ corpus/chỉ số, không kết luận đạt E30. |
| T11 người đọc, M11 | COMPLETED_WITH_LIMITATIONS (27/12/2026) | [Kết quả và giới hạn](t11/ket-qua.md). Chỉ một người độc lập. Không suy PASS cho AC04 hoặc AC08. |
| M01–M10 trước gate UTC | NOT VERIFIED khi đó | Các lát cắt từng phần trong report không thay thế corpus, mẫu và gate bắt buộc của từng chỉ số. |

**Gate backend UTC lịch sử: FAIL**, theo handoff điều phối: 665 test, 9 failure, 14 skipped. Gate cuối đã chạy lại như trên. Không coi gate lịch sử hoặc kết quả browser trước gate là xác nhận toàn bộ backend.

**T06 lệnh thực tế**, từ `BE/EduMate/EduMate` với `DB_USERNAME=root`, `DB_PASSWORD` lấy từ file mật khẩu tạm của container, `W10_READ_AUDIT=true`, `JAVA_TOOL_OPTIONS=-Duser.timezone=UTC` và `DB_URL=jdbc:mysql://127.0.0.1:13348/app_test?allowPublicKeyRetrieval=true&useSSL=false`:

```powershell
.\gradlew.bat --no-daemon --max-workers=2 --project-cache-dir D:/w10-t06-project-cache --init-script "$env:TEMP/edumate-w10-t06.init.gradle" test --tests '*W10ReadSideEffectIntegrationTest' --console=plain
```

Init script đặt build tại `D:/w10-t06-build`. Lượt cuối **PASS**, 1 test, 0 lỗi, 0 skipped; XML tại `D:/w10-t06-build/test-results/test/TEST-com.uit.se.doan2.edumate.W10ReadSideEffectIntegrationTest.xml`. Test bật general log trong server thử nghiệm riêng, kiểm cả Query/Execute qua filter/controller, tắt lại sau từng request và chỉ báo số đếm; không đưa log thô, thông tin xác thực hoặc payload vào note. 8 ca bảo mật gồm thiếu xác thực, ADMIN-only, chủ khác và ghép sai plan/revision, mỗi trường hợp trên hai endpoint. Các ca profile thiếu, ID sai, tài nguyên thiếu và lỗi repository giả lập được đo riêng trong 21 lượt. Quan sát: M07 lát cắt 0/8; M08 lát cắt 0/21 theo spy; M09 lát cắt 0/21 theo general log; T09 7 SELECT cho cả 2 và 10 phiên. Phép đo đã chạy lại sau source freeze như trên. Đây là phép đo corpus cô lập, không phải kết luận toàn cục. Lượt đầu đặt build ở ổ C trong khi project ở D **FAIL trước khi chạy test** với `other has different root`; chuyển build/cache riêng sang ổ D rồi chạy lại PASS.

**E30 replay trước gate UTC**, theo handoff agent: `gradlew.bat --no-daemon checkstyleTest test --tests '*E30ManualHistoryIntegrationTest' --tests '*E30StrategyMatrixIntegrationTest' --tests '*E30CopyHistoryIntegrationTest'` trên MySQL `127.0.0.1:13342/edumate_test`, `E30_CAPTURE=%TEMP%/edumate-w10-capture`, JVM mặc định Bangkok: **PASS**. XML: `%TEMP%/edumate-w10-writer-evidence/TEST-com.uit.se.doan2.edumate.E30{ManualHistory,StrategyMatrix,CopyHistory}IntegrationTest.xml`; không có run ID riêng. Trên gate UTC sau đó tại `%TEMP%/edumate-w10-utc-gate-13343`, XML ba lớp này ghi 22 test PASS, 0 skipped; gate tổng vẫn FAIL như trên. Native WORKFLOW REPLAN success/fallback, SINGLE/MULTI REPLAN success và SINGLE PARTIAL có GET/oracle trong lát cắt này; các lớp kế thừa chạy lặp không cộng thành mẫu mới. Một legacy null trả thiếu và một legacy grounded được kiểm một phần; M10 toàn bộ vẫn NOT VERIFIED. Chưa tách đầy đủ mọi mệnh đề nguyên tử, provenance và summary, nên không công bố tổng M06.

Theo handoff E30, 50 lượt trong matrix gồm số dòng mới/bản sao: GENERATE SUCCESS 8/0, REPLAN SUCCESS 4/8, GENERATE FALLBACK 6/0, REPLAN FALLBACK 3/6, GENERATE PARTIAL 6/0 và REPLAN PARTIAL 3/6. Oracle đối chiếu text, factor và ID khớp 50/50 trong mẫu này; manual service thêm 1/1 và lịch sử so ba cặp hẹp. Các nhánh AI trong matrix dùng test double; các lát cắt native trên chưa có số allocation tách riêng. Không cộng các lượt kế thừa lặp hoặc suy rộng tỷ lệ này thành kết quả toàn corpus.

Lượt browser trước sửa phát hiện focus rơi khỏi dialog khi nút retry biến mất, khiến Escape không đóng; đã sửa và chạy lại browser thành công. Một lượt script kiểm form trước đó **FAIL** do chọn `input[type=date]` trong khi date picker dùng text input; lượt sau dùng thay đổi ghim chưa lưu và PASS. Lượt full FE đầu sau đổi BaseButton **FAIL** hai test Calendar do shallow stub; đã sửa test để render BaseButton thật và chạy lại gate PASS như trên.
