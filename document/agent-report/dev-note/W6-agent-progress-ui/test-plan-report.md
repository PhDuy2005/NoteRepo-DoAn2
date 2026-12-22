# Test Plan / Report

[Chỉ mục](../W6-agent-progress-ui.md)

## Test Plan

Theo [ma trận T1–T7](../../dev-plan/W6-agent-progress-ui/test-plan-report.md#test-plan).

## Test Report

| Ca | Kết quả | Phạm vi kiểm chứng |
|---|---|---|
| T1 | PASS (fixture FE) | DOM hiển thị snapshot hiện tại, chuyển pha trong lúc đóng và không diễn lại các bước sau terminal. |
| T2 | PASS (fixture FE) | Vai trò đang chạy song song, thông báo lượt sửa, trạng thái thiếu snapshot và bước dự phòng gộp. |
| T3 | PASS (fixture FE và Chrome) | Seq cũ hoặc trùng, EOF, reconnect, reload, phần mở rộng thiếu/sai, hết lượt kết nối lại, cùng runId và một POST. |
| T4 | PASS (fixture FE) | Đổi tuần hoặc phiên đăng nhập hủy stream, callback muộn bị bỏ qua, khung SSE sai run/tuần bị từ chối, payload progress qua parser chỉ giữ trường cho phép. |
| T5 | PASS (fixture FE và Chrome) | Khôi phục sau lỗi tải nháp, đổi con trỏ, lỗi khi đóng, bản nháp đúng revision, giữ lịch Active trước Apply. |
| T6 | PASS (Chrome) | 360×900 và 1440×900, đóng bằng nút/Escape/nền, Tab và Shift+Tab, khóa nền, trả focus, cập nhật khi đóng, focus đến bản nháp. Giả lập reduced motion và touch ở 360 px. |
| T6 | NOT RUN | Lời đọc của trình đọc màn hình trên thiết bị thật. |
| T1, T3–T5 | PASS (HTTP + MySQL) | Worker chuẩn deterministic trả QUEUED/RUNNING/SUCCEEDED qua SSE. GET và SSE mở lại trả cùng snapshot terminal. GET và SSE từ chối khách 401 và tài khoản khác 404. Revision 1 trở thành Active chỉ sau Apply 200. |
| T2 | NOT RUN (provider thật) | Chrome dùng vai trò mô phỏng. Lượt HTTP chạy deterministic với provider tắt. |
| T7 | PASS (MySQL và unit test) | Nâng schema có dữ liệu lên V11, đọc lại snapshot, chặn seq cũ và cập nhật sau terminal. Unit test gây lỗi ghi snapshot và xác minh publish vẫn chạy. Kiểm tra repository interface đạt. |
| T7 | NOT RUN | So sánh số lượt gọi model của cùng một fixture với hai cấu hình bật và tắt chi tiết tiến trình. |

Chrome 159.0.8154.110 chạy /planner ở API mode với SSE qua HTTP fixture. Dùng Playwright Core cài cục bộ và trình duyệt được chọn qua biến môi trường.

```powershell
$env:W2_TEST_CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe'
node FE/scripts/w6-progress-browser.cjs
node .agents/skills/edumate-ui-review/scripts/check-tokens.cjs FE/src/components/domain/PlanningRunProgress.vue
```

Hai lệnh **PASS**. Kết quả Chrome nằm tại FE/.tmp/w6-progress-browser-evidence/report.json và các ảnh cùng thư mục. Kiểm tra token có 0 tham chiếu chưa giải quyết.

Từ thư mục FE, lượt kiểm tra cuối chạy tuần tự sau thay đổi giao diện.

```powershell
npm.cmd test
npm.cmd run type-check
npm.cmd run build
```

**PASS** 255 test trong 33 file, type-check và production build. Lượt trước chạy nhiều tác vụ đồng thời có ba timeout 15 giây ở authStore, appShell và apiAppShell. Cả ba ca đều đạt ở lượt cuối.

Kiểm thử HTTP với Boot JAR cuối chạy trên MySQL cục bộ với schema fixture riêng edumate_progress_1a28d1c30e, Flyway V11 thành công và API phục vụ qua 127.0.0.1:18196. Lượt 1 của tuần 2026-12-28 mở SSE trong 174 ms. Các snapshot quan sát được có seq 1, 3, 4, 5. Snapshot cuối ở SAVE, hoàn tất đủ bốn mốc, không có vai trò đang chạy và fallback=false. Backend fixture đã dừng sau khi chạy.

```powershell
node "$env:TEMP/edumate-w6-progress-http-runner.cjs" BE/EduMate/EduMate/build/libs/EduMate-0.0.1-SNAPSHOT.jar
```

**PASS** với runner cục bộ. Runner gọi bản fixture tạm của w64-sse-http.cjs có bổ sung assertion cho snapshot tiến trình.

Từ thư mục BE/EduMate/EduMate, Checkstyle và PMD trên mã nguồn cuối đều **PASS**.

```powershell
.\gradlew.bat checkstyleMain checkstyleTest pmdMain pmdTest --offline
```

**PASS** 43/43 ca backend tập trung trên MySQL 8.0.45 mới, với JVM và phiên MySQL đặt UTC. Có schema riêng cho migration test. Các ca gồm tracker, lỗi ghi tiến trình, migration, sửa đổi bản nháp cạnh tranh với Apply, hàng đợi và tracing. Boot JAR cũng **PASS**.

```powershell
.\gradlew.bat bootJar test --tests '*PlanningWorkerIntegrationTest' --tests '*PlanningRunMigrationIntegrationTest' --tests '*PlanningProgressTrackerTest' --tests '*PlanningWorkerProgressTest' --tests '*PlanningApplyConcurrencyIntegrationTest' --tests '*PlanningQueueConsistencyIntegrationTest' --tests '*PlanningTraceCorrelationIntegrationTest' --offline
```

Lượt hồi quy đầy đủ trên fixture MySQL sạch với JVM và phiên MySQL đặt UTC **PASS**. Gradle phát hiện 394 ca, 386 PASS, 0 FAIL và 8 NOT RUN do điều kiện fixture của các ca canary/provider và hai migration test cũ của W4/W5. Migration W6 từ V10 lên V11 **PASS**. Báo cáo HTML nằm trong BE/EduMate/EduMate/build/reports/tests/test/index.html.

```powershell
.\gradlew.bat test --rerun-tasks --offline
```

Lượt hồi quy trước trên catalog dùng lại có 5 FAIL, gồm 2 lỗi hàng đợi đầy, 2 sai lệch múi giờ và 1 lỗi timing của trace. Các ca này đều đạt ở lượt chạy cuối trên fixture sạch.
