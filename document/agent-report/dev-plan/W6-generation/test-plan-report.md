# Test Plan / Report

[Chỉ mục](../W6-generation.md)

## Test Plan — chưa thực thi

Dùng DB disposable riêng; verify datasource thực trước fixture cleanup. Không dùng DB demo đang chạy. Freeze tên tests mới khi implementation, không giả tên test đang tồn tại.

| Nhóm | Ca cần chạy | Lệnh / cách thực hiện dự kiến |
|---|---|---|
| Backend | Worker CAS/recovery/deadline, provider failures, Apply stale/race/replay, archive atomic rollback | Tại BE/EduMate/EduMate: `./mvnw.cmd verify` với env datasource test cô lập, kiểm tra Maven profiles trước chạy |
| Static architecture | Services không query; repository methods, JPA invariants | `rg -n 'JdbcTemplate|EntityManager|createQuery|createNativeQuery' BE/EduMate/EduMate/src/main/java`, review từng match; verify Checkstyle/PMD build config |
| FE | Generate/poll/review/confirm Apply, errors, stale, unmount/late responses, totals | Tại FE: `npm.cmd run test`, `npm.cmd run type-check`, `npm.cmd run build` |
| Integration/browser | API thật + browser: generate→draft→Apply; fallback; edit input trong lúc compute; two tabs; archive+Apply rollback | Tạo scenario script sau contract freeze; ghi exact command/run ID và artifacts trong dev-note |
| Regression | W1–W4 ownership/versioning/archive và envelope | Chạy tests hiện có trong verify/FE test; ghi failures, không silently defer |
| Provider/performance | Real provider spike và ≥ corpus bình thường/overload/failure, record accepted→terminal và accepted→visible UI latency | W6 ghi model/env/prompt versions, sample count, p50/p95/max, timeout/fallback ratio; không log prompt thô |

Fixtures phải phủ adjacent intervals/deadline equality/midnight/sleep/daily cap; protected past và pin conflict; remaining nhỏ hơn min; no tasks/no capacity; cross-owner IDs; other-week overcommit; task/archive/input change khi compute hoặc Apply. W6 thêm provider JSON xấu/unknown ref, restart, lease hết hạn, response muộn và replay payload khác.

## Test Report

**N/A — chưa triển khai W5/W6; application checks NOT RUN trong lượt lập plan.** Không có PASS runtime hay benchmark. Khi triển khai tạo dev-note với PASS/FAIL/NOT RUN, exact commands, datasource guard, run IDs và evidence; liên kết từ đây và Evidence đến report đó. Không tạo dev-note placeholder.

