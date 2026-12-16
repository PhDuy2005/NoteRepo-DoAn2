# Test Plan / Report

[Chỉ mục](../W5-planning-foundation.md)

## Test Plan — chưa thực thi

Dùng DB disposable riêng; verify datasource thực trước fixture cleanup. Không dùng DB demo đang chạy. Freeze tên tests mới khi implementation, không giả tên test đang tồn tại.

| Nhóm | Ca cần chạy | Lệnh / cách thực hiện dự kiến |
|---|---|---|
| Backend | Migration/FK/pointers, each BR boundary, owner isolation, fallback/cross-week, Session impact | Tại BE/EduMate/EduMate: `./gradlew.bat --no-daemon check bootJar` với env datasource test cô lập; build hiện hành dùng Gradle |
| Static architecture | Services không query; repository methods, JPA invariants | `rg -n 'JdbcTemplate|EntityManager|createQuery|createNativeQuery' BE/EduMate/EduMate/src/main/java`, review từng match; verify Checkstyle/PMD build config |
| FE | Read active/draft DTO và empty/owner errors khi có consumer | Tại FE: `npm.cmd run test`, `npm.cmd run type-check`, `npm.cmd run build` |
| Integration/browser | Read API trên MySQL thật; không dùng fixture tạo plan làm chứng cứ Generate | Tạo scenario script sau contract freeze; ghi exact command/run ID và artifacts trong dev-note |
| Regression | W1–W4 ownership/versioning/archive và envelope | Chạy tests hiện có trong verify/FE test; ghi failures, không silently defer |
| Provider/performance | N/A real provider ở W5; đo pure validator/fallback với corpus khi code có | W6 ghi model/env/prompt versions, sample count, p50/p95/max, timeout/fallback ratio; không log prompt thô |

Fixtures phải phủ adjacent intervals/deadline equality/midnight/sleep/daily cap; protected past và pin conflict; remaining nhỏ hơn min; no tasks/no capacity; cross-owner IDs; other-week overcommit; task/archive/input change khi compute hoặc Apply. W6 thêm provider JSON xấu/unknown ref, restart, lease hết hạn, response muộn và replay payload khác.

## Test Report

Kết quả thực thi thuộc [dev-note / Test Report](../../dev-note/W5-planning-foundation/test-plan-report.md). Phần này không sao chép kết quả vào kế hoạch. Lượt lập plan ban đầu chưa chạy application checks hay benchmark.
