# Test Plan / Report

[Chỉ mục](../W5-planning-foundation.md).

## Test Plan

[Kế hoạch kiểm thử W5](../../dev-plan/W5-planning-foundation/test-plan-report.md). Dùng Gradle theo build hiện hành. Các test có dọn fixture phải qua datasource guard; upgrade catalog tách suite catalog. FE/browser N/A ở W5 vì không thêm consumer hay workflow UI.

## Test Report

### Kết quả cuối — PASS, exit 0

Từ `BE/EduMate/EduMate`, nạp biến môi trường từ file local ignored `.env.w5-verification`, đặt `W5_UPGRADE_DB_URL=jdbc:mysql://127.0.0.1:13375/app_test`, rồi chạy:

```powershell
.\gradlew.bat --no-daemon --continue check bootJar
```

PowerShell gọi wrapper qua `cmd.exe /d /c` để redirect stdout/stderr vào `build/w5-gate-complete.log`, tránh native stderr bị biến thành PowerShell terminating error. **BUILD SUCCESSFUL in 1m 41s**, exit 0. XML cuối xác nhận **174 tests, 173 PASS, 0 FAIL/errors, 1 SKIP**. Bảy suite W5 có tổng **20 tests PASS**:

| Suite / check | Kết quả | Bằng chứng / AC |
|---|---|---|
| `PlanningEngineTest` | PASS 12 | BR boundaries, protected/pin, ongoing demand, priority, deterministic corpus, DST; AC03–05 |
| `PlanningQueryServiceTest` | PASS 1 | Task changed = remove/add, moved và active stale semantics; AC02 |
| `PlanningSnapshotServiceTest` | PASS 1 | Owner lock, profile/busy/sleep, protected/reservations; AC04 |
| `SessionCourseArchiveAdapterTest` | PASS 1 | Time boundary + owner-scoped provider; AC06 |
| `PlanningMigrationIntegrationTest` | PASS 1 | Dedicated empty app_test, V6 populated→V7, owner/week/revision/allocation/pointer constraints; AC01 |
| `PlanningQueryIntegrationTest` | PASS 1 | MySQL + MockMvc auth/ADMIN owner isolation, wrong plan, headers, real allocation/warning JSON/diff; AC02 |
| `PlanningSnapshotIntegrationTest` | PASS 3 | Real active/history/other-week data, UTC round-trip, unchanged effort, concurrent owner lock, Clock/fingerprint boundary; AC04/06 |
| Existing regression tests | PASS 153, NOT RUN 1 (SKIP) | W1–W4/security/envelope/provider; `TaskMigrationIntegrationTest` SKIP vì không có `W4_UPGRADE_DB_URL` |
| Checkstyle main/test | PASS | Zero errors trong `build/reports/checkstyle/{main,test}.xml` |
| PMD main/test | PASS | Zero violations trong `build/reports/pmd/{main,test}.xml`; không còn suppression mới |
| JaCoCo report / bootJar | PASS | `build/reports/jacoco/test/`, `build/libs/`; lệnh tổng exit 0 |
| Static architecture / whitespace | PASS | Main Java query scan và `git diff --check`; chi tiết ở Evidence |
| FE/browser / live network HTTP | NOT RUN — N/A | Không có consumer mới; API coverage là MockMvc trên MySQL, không phải browser hoặc app server mạng thật |
| Provider benchmark / LLM / Apply / check-in | NOT RUN — ngoài gate W5 | Không dùng test elapsed time làm benchmark; W6/W8 cần kiểm riêng |

Trước full cuối, lượt focused `./gradlew.bat --no-daemon --continue test --tests *PlanningSnapshotIntegrationTest checkstyleMain checkstyleTest pmdMain pmdTest` PASS exit 0, 3 snapshot tests PASS (`build/w5-snapshot-retest.log`). Cây backend của hai lượt có cùng code digest ghi ở Evidence. Catalog upgrade được reset **chỉ trong container kiểm thử riêng** trước mỗi lượt full có upgrade test; suite catalog không dùng cho upgrade.

### Lịch sử failures và retest

Lượt đầu chạy `./gradlew.bat --no-daemon --continue check bootJar` từ backend root với env `.env.w5-verification` và `W5_UPGRADE_DB_URL=jdbc:mysql://127.0.0.1:13375/app_test`. Máy báo cáo 172 tests: 169 PASS, 2 FAIL, 1 SKIP. Report được giữ riêng trong `BE/EduMate/EduMate/build/w5-run-initial/`; log khởi động `build/w5-gate-initial.log`. PowerShell xử lý native stderr thành lỗi ở wrapper, nên không dùng log thiếu phần cuối để kết luận exit code Gradle; test/quality XML xác nhận gate FAIL.

- FAIL: `PlanningQueryServiceTest.diffUsesStableIdentityAndActiveRevisionIsNotStale`: task đổi còn bị liệt kê `unchanged`; đã sửa bộ lọc và chờ retest.
- FAIL: `PlanningSnapshotIntegrationTest.realActiveSessionsProtectReserveAndBlockArchive`: fixture thời gian không xác định làm history-only bị blocked; chuyển sang Clock mock cố định và chờ retest.
- SKIP: `TaskMigrationIntegrationTest` cũ vì không cung cấp `W4_UPGRADE_DB_URL`; khác với migration V6→V7 W5 đã chạy.
- W5 migration V6→V7, query integration, engine 12 tests và snapshot/provider unit đã PASS ở cây lượt đầu. Các fixture/refactor bổ sung sau đó cần retest trước nghiệm thu.
- Checkstyle lượt đầu: 2 lỗi main, 50 lỗi test. PMD lượt đầu: complexity ở provider/engine/snapshot và duplicate literal trong query integration. Không hạ rule hoặc suppress để bỏ qua.

Lượt `build/w5-gate-final.log`: FAIL ở compile test vì overload AssertJ khi truyền trực tiếp generic TransactionTemplate result; sửa bằng biến Long tường minh. Main Checkstyle/PMD và bootJar PASS trong lượt này; test không chạy.

Lượt `build/w5-gate-retest.log`: 174 tests, 171 PASS, 2 FAIL, 1 SKIP. Query diff đã PASS; concurrency owner lock với reservation thật PASS. Hai FAIL còn lại ở history/Clock snapshot xác định thêm lỗi timezone JDBC fixture, không chỉ Clock. PMD test còn CloseResource ở executor. Reports giữ tại `build/w5-run-retest/`. Đã sửa fixture UTC có kiểm JPA round-trip và try-with-resources; đang retest trước khi kết luận.

| Check | Trạng thái | Lệnh / bằng chứng |
|---|---|---|
| DB test infrastructure | PASS | `docker run --detach --name edumate-w5-mysql --publish 127.0.0.1:13375:3306 --env-file BE/EduMate/EduMate/.env.w5-verification mysql:8.4`; MySQL `SELECT VERSION()` trả `8.4.9` |
| Compile / pure tests | PASS cuối | 12 engine tests PASS trên cây cuối |
| MySQL integration / migration | PASS cuối | W5 migration/query/snapshot/race PASS; giữ lịch sử FAIL ở trên |
| Checkstyle / PMD / package | PASS cuối | Lệnh tổng và các XML cuối zero violations |
| FE/browser | NOT RUN — N/A | W5 không thêm consumer FE; không coi mock planner là Generate/Apply backend |
| Generate/Apply/check-in | NOT RUN — ngoài W5 | W6/W8 |

Không dùng report cũ trong `build/reports` làm bằng chứng cho lượt này. Kết quả cuối phải gắn với cây code sau các lần sửa.


### Finding verification 2026-12-16

From `BE/EduMate/EduMate`:

```powershell
.\gradlew.bat --no-daemon --continue test --tests "*PlanningEngineTest" --tests "*PlanningEngineTrustedFlagsTest" --tests "*PlanningFallbackRegressionTest" --tests "*PlanningQueryServiceTest" --tests "*PlanningSnapshotServiceTest" checkstyleMain checkstyleTest pmdMain pmdTest
```

- **PASS** final run, exit 0: 18 tests, 0 failures/errors/skips (12 existing engine, 3 trusted flags, 1 fallback regression, 2 service); Checkstyle and PMD main/test PASS. `git diff --check` at repository root PASS.
- **FAIL** first run: 17 tests, one protected fixture failed the priority check; PMD reported cyclomatic complexity 11. The helper and fixture were adjusted.
- **FAIL** second run: 18 tests, one failure in the same priority fixture; Checkstyle and PMD PASS. The final fixture sets remaining demand to 60 because checked-in allocations are excluded from the remaining allocation total.
- **NOT RUN** full `check bootJar`, database integration, browser and Generate/Apply workflow after the fixes. The full gate above is historical and does not verify the modified tree.


### Latest clean gate 2026-12-16

- **PASS** `clean check bootJar`, exit 0, 3m 13s: 181 tests, 180 passed, zero failures/errors, one skipped. W5 migration, query and snapshot integration tests passed. Checkstyle, PMD, JaCoCo and bootJar passed. Log: `BE/EduMate/EduMate/build/w5-stable-gate.log`; XML: `build/test-results/test/`.
- **NOT RUN** W4 upgrade test: `W4_UPGRADE_DB_URL` was unset; it requires its own empty catalog. Browser and Generate/Apply integration remain outside this gate.
- **FAIL, expected red**: the two exact regression methods `anyPreferenceDoesNotSplitFeasibleHour` and `morningPreferenceDoesNotSplitFeasibleHour` failed assertions on the pre-fix fallback, two tests / two failures. Evidence: `build/w5-exact-red.log` and `build/w5-exact-red.xml`. The restored implementation passed the targeted green run.
- An earlier full run overlapped a temporary baseline file swap and is invalid evidence; a separate baseline attempt with a BOM failed compilation and is not behavioral evidence. Neither is used for the result above.

The following is the full gate command executed from `BE/EduMate/EduMate`. It loads the ignored local env file without printing secrets, overrides the two URLs for the isolated container, and writes output to a local log:

```powershell
@'
import os, subprocess
from pathlib import Path
for line in Path('.env.w5-verification').read_text(encoding='utf-8').splitlines():
    if line and not line.startswith('#') and '=' in line:
        key, value = line.split('=', 1)
        os.environ[key] = value
os.environ['DB_URL'] = 'jdbc:mysql://127.0.0.1:13376/edumate_test'
os.environ['W5_UPGRADE_DB_URL'] = 'jdbc:mysql://127.0.0.1:13376/app_test'
os.environ.pop('W4_UPGRADE_DB_URL', None)
with open(os.path.join(os.environ['TEMP'], 'edumate-w5-stable-gate.log'), 'w', encoding='utf-8') as log:
    result = subprocess.run(['cmd.exe', '/d', '/c', 'gradlew.bat', '--no-daemon', '--continue', 'clean', 'check', 'bootJar'], stdout=log, stderr=subprocess.STDOUT)
raise SystemExit(result.returncode)
'@ | python -
```

The container was created using `docker run --detach --name edumate-w5-gate-20261216 --publish 127.0.0.1:13376:3306 --env-file .env.w5-verification mysql:8.4`. Before the valid gate, only this new container's `app_test` and `edumate_test` databases were dropped and recreated empty, with privileges granted to the test user. It was stopped with `docker stop edumate-w5-gate-20261216` after the run.

Exact red and green commands, from the backend root:

```powershell
.\gradlew.bat --no-daemon test --tests '*PlanningFallbackRegressionTest.anyPreferenceDoesNotSplitFeasibleHour' --tests '*PlanningFallbackRegressionTest.morningPreferenceDoesNotSplitFeasibleHour'
.\gradlew.bat --no-daemon test --tests '*planning.engine.*' --tests '*PlanningQueryServiceTest' --tests '*PlanningSnapshotServiceTest'
```

For red, the fallback source was temporarily replaced with its bytes from `git show HEAD:BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/engine/PlanningFallback.java`; the working implementation was backed up and restored byte-for-byte in a `finally` block. Red exited 1 with both assertions failing. After restoration, green exited 0 with 21 tests passed and none skipped.
