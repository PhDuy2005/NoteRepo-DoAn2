# W1 — Test Plan/Report

## Test plan

| Lớp | Kế hoạch | Bằng chứng cần ghi |
|---|---|---|
| An toàn datasource/W0 | Trước integration fixture có thao tác xóa, xác minh datasource Spring thực tế trỏ MySQL test cô lập kể cả khi config override; xác nhận sai datasource dừng trước SQL xóa. | Config hiệu lực, datasource host/schema đã che thông tin nhạy cảm, kết quả guard, cleanup theo thứ tự phụ-trước-cha. |
| Backend | Trong `BE/EduMate/EduMate`, chạy `./gradlew --no-daemon clean check bootJar`; PowerShell: `./gradlew.bat --no-daemon clean check bootJar`. Dùng DB test cô lập. | Lệnh, exit status, Checkstyle, PMD, test, JaCoCo và log Flyway. |
| Frontend | Trong `FE`, chạy `npm.cmd ci`, `npm.cmd run type-check`, `npm.cmd test`, `npm.cmd run build`. | Lệnh, exit status và output tương ứng; ghi riêng audit advisories. |
| Integration/browser | Dùng MySQL backend thật, kiểm tra hai tab/hai tài khoản/reload, logout-login, validation/network errors và response cũ sau đổi tài khoản. | URL/build SHA, role/account fixture, bước tái hiện, API/browser evidence/screenshot và PASS/FAIL/NOT RUN. |
| Handoff | Ghi commit SHA, CI link và kết quả theo từng nhóm AC. | Không gộp browser, API, unit/integration test thành một claim. |

## Test report

Implementation test outcomes và runtime evidence là authoritative trong [W1 dev-note Test Report](../../dev-note/W1-student-profile/test-plan-report.md). Không nhân bản trạng thái PASS/FAIL/NOT RUN trong plan này.
