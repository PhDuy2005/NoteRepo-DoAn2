# Test Plan / Report

[Chỉ mục](../W6-generation.md)

## Test Plan — chưa thực thi

Dùng DB disposable riêng; verify datasource thực trước fixture cleanup. Không dùng DB demo đang chạy. Freeze tên tests mới khi implementation, không giả tên test đang tồn tại.

| Nhóm | Ca cần chạy | Lệnh / cách thực hiện dự kiến |
|---|---|---|
| Backend | Worker CAS/recovery/deadline, provider failures, Apply stale/race/replay, archive atomic rollback | Tại BE/EduMate/EduMate: `./gradlew.bat check` với env datasource test cô lập, kiểm tra cấu hình test trước chạy |
| Static architecture | Services không query; repository methods, JPA invariants | `rg -n 'JdbcTemplate|EntityManager|createQuery|createNativeQuery' BE/EduMate/EduMate/src/main/java`, review từng match; verify Checkstyle/PMD build config |
| FE | Generate/poll/review/confirm Apply, errors, stale, unmount/late responses, totals | Tại FE: `npm.cmd run test`, `npm.cmd run type-check`, `npm.cmd run build` |
| Integration/browser | API thật + browser: generate→draft→Apply; fallback; edit input trong lúc compute; two tabs; archive+Apply rollback | Tạo scenario script sau contract freeze; ghi exact command/run ID và artifacts trong dev-note |
| Regression | W1–W4 ownership/versioning/archive và envelope | Chạy tests hiện có trong Gradle check/FE test; ghi failures, không silently defer |
| Provider/performance | Real provider spike và ≥ corpus bình thường/overload/failure, record accepted→terminal và accepted→visible UI latency | W6 ghi model/env/prompt versions, sample count, p50/p95/max, timeout/fallback ratio; không log prompt thô |

Fixtures phải phủ adjacent intervals/deadline equality/midnight/sleep/daily cap; protected past và pin conflict; remaining nhỏ hơn min; no tasks/no capacity; cross-owner IDs; other-week overcommit; task/archive/input change khi compute hoặc Apply. W6 thêm provider JSON xấu/unknown ref, restart, lease hết hạn, response muộn và replay payload khác.

Provider tests: separately test OpenAI-compatible and Ollama native tool calls, round trips, malformed arguments, concurrency and timeout/cancellation. Record unsupported and unverified capabilities honestly.

Add the ten-family comparative corpus described in the [evaluation strategy](../../../approved-application-docs/system-design/07-evaluation-strategy.md); report raw AI, product results and architecture completion separately. Fallback is not AI success; full benchmark is planned for W11.

## Test Report

**NOT RUN — chưa chạy kiểm thử ứng dụng W6 hay benchmark trong lượt lập kế hoạch này.** Đây là trạng thái lịch sử của lượt lập kế hoạch, không kết luận W5 chưa triển khai hoặc phủ nhận kết quả W5; xem [dev-note W5](../../dev-note/W5-planning-foundation.md) để biết kết quả thực tế. Không có bằng chứng PASS runtime W6 trong lượt này. Khi có kết quả mới, cập nhật dev-note hiện có với PASS/FAIL/NOT RUN, exact commands, datasource guard, run IDs và evidence; liên kết từ đây và Evidence đến report đó.



Current implementation and test results: [dev-note](../../dev-note/W6-generation/test-plan-report.md).
