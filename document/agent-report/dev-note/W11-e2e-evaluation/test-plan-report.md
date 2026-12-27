# Test Plan / Report · Phase 1

[Chỉ mục](../W11-e2e-evaluation.md) · [Thiết kế harness](detail-design.md) · [Gate A–C](evidence.md)

## Test Plan

Theo [T00–T01](../../dev-plan/W11-e2e-evaluation/test-plan-report.md), đối chiếu 2 lần dựng trên schema trống, thử parity và mutation offline, rồi kiểm từng ca E01–12. Kỳ vọng lấy từ [bảng đánh giá](../../../approved-application-docs/system-design/07-evaluation-strategy.md). Một ca sai làm Gradle và runner trả mã khác 0. Không chuyển lỗi đã biết thành skip.

## Test Report

Base `19377bd45102673d087667ea9f5ed9262959e2d9` cộng thay đổi trong working tree. Chạy từ gốc repo Windows, JDK 21 UTC, MySQL 8.4.13.1 portable, Gradle 9.9.3 offline, Spring test, không kết nối model. Thư mục cục bộ `.tmp/evidence/w11/` theo run bên dưới. Các lệnh thử trước dùng phiên bản runner tại thời điểm đó.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 probe01 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 probe02 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 probe03 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13412
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 phase1-01 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13413
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 final01 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13414
```

Dùng tên run mới để chạy lại. [Runner](../../../../scripts/w11.ps1) ghi chính xác filter Gradle. `final01/environment.json` và `environment.sha256` khóa SHA nền, tree, 328 hash nguồn và cấu hình gồm migration. `app_test/` và `edumate_test/` dưới `final01/` có `manifest.json`, `results.csv`, `gradle.log`, `xml/TEST-*.xml`, các file `E##-seed.json`, `-admission.json`, và với ca đi tiếp có `-policy.json`, `-snapshot.json`, `-candidate.json`, `-draft.json`. Các offset tính từ 00:00 thứ Hai. Manifest SHA-256 `ed5c1e10aab76b9e274c093d70581f1eb85778674b975a10e439161f2ca381f5`.

### Nhật ký trước lượt cuối

- **FAIL probe01**. Client MySQL chưa kết nối đúng, dừng instance riêng, chuyển sang cờ dài. **FAIL probe02**. Compile trước khi có W11Executor, thiếu manifest đầu cho lần dựng lại và test gap 16 phút đặt sai tổng phút. Lượt này dùng build mặc định, có quan sát DevTools khởi động lại ứng dụng local. Từ probe03 đã tách build dưới thư mục run.
- **FAIL probe03**. Schema đầu còn E11 và control 16 phút. Sau khi sửa control thành hai phiên 60 phút, schema sau còn E11. **FAIL phase1-01**. Schema đầu 62/63, schema sau 29/30, E11 sai. Có thay đổi mã test giữa hai lần dựng ở các lượt phát triển nên không dùng làm cặp cuối.
- **FAIL static01**. Checkstyle có một dòng dài. PMD có hai hàm nhiều nhánh và một cảnh báo CloseResource. Đã tách hàm, mở rộng kiểm protected và đóng executor cũ.

### Lệnh kiểm tra tĩnh

Từ root, chạy riêng cho `static01` rồi `static02`, mỗi lượt dùng init script lưu tại thư mục tương ứng, lọc bảy file Java đã đổi.

```powershell
$env:W11_STATIC = (Resolve-Path .tmp/evidence/w11/static02).Path
$env:JAVA_TOOL_OPTIONS = '-Duser.timezone=UTC -XX:TieredStopAtLevel=1'
Push-Location BE/EduMate/EduMate
.\gradlew.bat --offline --no-daemon --console=plain --continue --init-script "$env:W11_STATIC/static.gradle" checkstyleTest pmdTest
Pop-Location
git diff --check
git diff --cached --check
```

**PASS static02**. Bảy file Java, không có lỗi Checkstyle/PMD. Xem `static02/static.log` và `static02/build/reports/{checkstyle,pmd}/test.xml`.

**PASS** `git diff --check` và `git diff --cached --check`.

### Kết quả final01

**FAIL · exit 1**. `app_test` có 65 PASS, 1 FAIL, 0 skip. `edumate_test` chạy lại riêng W11 có 29 PASS, 1 FAIL, 0 skip. Cùng E11 ở hai lần dựng, 11/12 case T01 đạt mỗi lần. Không cộng hai lần thành 24 tình huống độc lập. Oracle 18/18 mỗi lần. MySQL riêng đã dừng.

### T00 · Offline

| Check | Kết quả | Bằng chứng |
|---|---|---|
| Manifest và R01 | PASS | 240 ô duy nhất cho một nhóm chưa chọn model. 12 C12 product NFR, 18 experimental, tất cả NOT RUN. Khóa hash manifest trước Generate. |
| Replay | PASS | 35/35 cặp SHA-256 trùng gồm 1 manifest, 12 seed, 11 policy và 11 snapshot. 11/11 draft JSON trùng. Tất cả 328 hash nguồn giữ nguyên. |
| E3/E4 | PASS trong script | `app_test/e3.json`, `e4.json`, XML MultiAgentPlanningStrategyTest 4/4 và MultiAgentExecutorRejectionTest 3/3. Mỗi đường thành công có 6 calls giả lập, 3 delegation, chọn cùng phiên 09:00–10:00. Overlap repair/Critic lần lượt 0 và 3.922.800 ns. Shutdown chặn late candidate, reject trước chạy trả lại quota và permit ở cả hai. Reject lúc submit job thứ hai là control riêng trên executor sản phẩm. |
| Budget | PASS 17/17 unit hiện có | XML PlanningBudgetPlannerTest. Policy E0 khóa 55/60 giây, repairCap 0. **NOT RUN** cưỡng chế matched chung trên các strategy. Thiếu cơ chế và cap đã chốt theo [ADR](minor-adr.md), matched NOT VERIFIED. |
| Gate A–C | PASS kiểm kê tài liệu | [Evidence](evidence.md). Không xác nhận gate. |

### T01 · Oracle và sản phẩm

| Case | Trạng thái | Expected và actual ở schema đầu |
|---|---|---|
| E01 | PASS | Hai phiên 60 phút, tổng 120. |
| E02 | PASS | Overlap WEEKLY/ONE_OFF và sleep cho phép 10:00–11:00. Bitmap trùng toàn tuần. |
| E03 | PASS | 08:00–09:00 kết thúc đúng đầu busy. |
| E04 | PASS | 45 phút đến 08:45 đúng deadline, thiếu 45. |
| E05 | PASS | 6 × 60 phút, đủ 360 và không vượt 180 mỗi phiên. |
| E06 | PASS | Cap 120 trên 300, thiếu 180, UNSCHEDULED_DEMAND. |
| E07 | PASS | Gap 10 bị cả oracle và validator từ chối theo 007. Draft hợp lệ 60 phút. |
| E08 | PASS | Cùng hạn, task thứ hai 4,7 thắng 2,0. Vector [60, 0]. |
| E09 | PASS | Task thứ hai hạn sớm hơn một phút thắng dù importance thấp. Vector [60, 0]. |
| E10 | PASS | 0 phút, NO_CAPACITY và RESIDUAL_BELOW_MINIMUM cho 20 phút. |
| E11 | **FAIL** | Kỳ vọng 422 và 0 run. `E11-admission.json` ghi HTTP 202 và 1 run. Không gọi worker. |
| E12 | PASS | Hết capacity cả tuần, draft rỗng, NO_CAPACITY và UNSCHEDULED_DEMAND cho 60 phút. |

**PASS** PlanningEngineTest 12/12. **PASS** W11OracleTest 18/18 ở schema đầu. 7 mutation 001–007 và 4 biến thể 008 (đúng lúc bắt đầu, đang diễn ra, kết thúc, đã qua) đều bắt đúng rule, valid control không lỗi. Thử độ dài 29/30/31 và 179/180/181, gap 14/15/16, trước/đúng/sau deadline, thứ tự ID. Không dùng kết quả validator production làm đáp án.

**NOT RUN** T02–09, UI/browser, canary, benchmark, migration upgrade riêng và full regression. Không có phép đo NFR thực tế.

### Đối soát artifact từ root

```powershell
$x='.tmp/evidence/w11/final01'
$files=Get-ChildItem "$x/app_test/*.sha256"
if ($files.Count -ne 35) {throw "Missing files $($files.Count)"}
foreach ($f in $files) {
    $hash = Get-Content $f.FullName
    foreach ($db in 'app_test','edumate_test') {
        $name = $f.BaseName
        if ((Get-FileHash "$x/$db/$name").Hash -ne $hash -or (Get-Content "$x/$db/$name.sha256") -ne $hash) {throw $name}
    }
}
Write-Output "Matched $($files.Count)"
foreach ($db in 'app_test','edumate_test') {
  $results = Import-Csv "$x/$db/results.csv"
  $results | Group-Object status | Select-Object Name,Count
  $results | Where-Object status -ne PASS | Select-Object check
  Get-Content "$x/$db/E11-admission.json"
}
foreach ($mode in 'e3','e4') {
  $a=Get-Content "$x/app_test/$mode.json" -Raw | ConvertFrom-Json
  $p=($a | Where-Object role -eq planner | Sort-Object start_ns)[1]
  $c=$a | Where-Object role -eq critic
  $ns=[Math]::Max([long]0,([Math]::Min($c.end_ns,$p.end_ns)-[Math]::Max($c.start_ns,$p.start_ns)))
  Write-Output "$mode overlap $ns ns"
}
Get-ChildItem "$x/app_test/E*-draft.json" | ForEach-Object {
    if ((Get-FileHash $_.FullName).Hash -ne (Get-FileHash "$x/edumate_test/$($_.Name)").Hash) {
        Write-Output "diff $($_.Name)"
    }
}
```
