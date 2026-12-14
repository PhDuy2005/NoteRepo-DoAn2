# W1 — Test Plan/Report (dev-note)

## Test Plan

Kế hoạch kiểm thử chính thức nằm trong [W1 dev-plan Test Plan](../../dev-plan/W1-student-profile/test-plan-report.md). Đợt review chạy lại backend, frontend và browser trên W1 đã tích hợp sau F-01 đến F-06.

## Test Report

### Kết quả review W1 ngày 2026-12-14

Baseline local và remote là `70cde8b`; kết quả dưới đây đến từ working tree đã sửa. QA dùng Java 21, Node 22, MySQL 8.0.45 trên `127.0.0.1:33321`. Schema `edumate_test`, `w1_browser` và `w1_legacy` phục vụ từng lượt chạy. Guard được đối chiếu trước khi chạy suite. Nó kiểm cả DB_URL và datasource/catalog thực tế trước khi dọn fixture. Artifacts cục bộ nằm trong `%TEMP%\edumate-w1-review-20261214`.

| Check | Status | Command và evidence |
|---|---|---|
| Backend đầy đủ | PASS | Từ `BE/EduMate/EduMate` chạy `.\gradlew.bat --no-daemon clean check bootJar`. 101/101 test, gồm 42 integration và 3 domain mới; 0 failure/error/skip. Checkstyle main/test, PMD main/test, JaCoCo và Boot JAR hoàn tất. JaCoCo ghi 528/569 dòng và 243/303 nhánh được phủ toàn backend. Log `be-check.log`, XML trong `build/test-results/test`. |
| Backend contract | PASS | Cùng lệnh Gradle. Integration checks xác minh JWT, role/owner, W0, validation bounds, nullable PATCH, unknown fields, hash đã lưu, POST replay sau PATCH, POST khác key chạy đồng thời (201/409), PATCH cùng version (200/409). |
| Khởi động và migrate DB sạch | PASS | `java -jar build/libs/EduMate-0.0.1-SNAPSHOT.jar` với `w1_browser` và cấu hình schema validation mặc định. `/actuator/health` trả UP, log Flyway ghi 3 migration thành công. SQL đọc lại `flyway_schema_history` xác nhận V1, V2, V3. |
| Upgrade V2→V3 và tài khoản cũ | PASS | `& (Join-Path $env:TEMP 'edumate-w1-review-20261214/verify-legacy.ps1') -Repo (Get-Location).Path`. JAR chạy đến V2 để đăng ký user, sau đó khởi động với V3 và schema validation mặc định. User cũ login, GET trả `404 PROFILE_REQUIRED`, POST trả 201, GET đọc lại đúng. MySQL có một profile và một receipt. Log `legacy-result.log`, `legacy-v2.log`, `legacy-v3.log`. |
| POST cùng key và atomicity | PASS | `node (Join-Path $env:TEMP 'edumate-w1-review-20261214/profile-api-review.cjs')`. HTTP thực trên Boot JAR trả hai snapshot 201 giống nhau cho hai POST cùng key. PATCH không hợp lệ không thay đổi profile, PATCH hợp lệ tăng version, replay vẫn trả snapshot gốc. MySQL xác nhận một profile và một receipt cho owner mô phỏng. |
| Frontend đầy đủ | PASS | Từ `FE` chạy `npm.cmd ci`, `npm.cmd run type-check`, `npm.cmd run test` và `npm.cmd run build`. 65/65 test trên 15 file. Các test mới dùng deferred promises cho POST/PATCH và kiểm tra draft khi `PROFILE_EXISTS`, retry sau phản hồi 2xx lỗi parse và body/headers thực tế. Suite có kiểm response đến muộn sau đổi account hoặc unmount. |
| Frontend build dùng cho E2E | PASS | `npm.cmd run build` với `VITE_STUDYFLOW_MODE=api`, `VITE_API_BASE_URL=http://127.0.0.1:18781/api/v1`. Chạy `node node_modules/vite/bin/vite.js preview --host 127.0.0.1 --port 15173 --strictPort`. FE và BE khác origin. Browser thực gọi các custom headers được cấu hình trong CORS. |
| Full npm audit | FAIL | `npm.cmd audit --json` exit 1, báo 2 package critical (`vitest`, `tinypool`) và 8 moderate. `npm.cmd ls vitest tinypool --all` cho thấy `vitest@3.2.7 → tinypool@1.1.1`. GitHub ghi hai advisory critical trực tiếp cho tinypool. [GHSA-5gmw-xhrv-c9v3](https://github.com/advisories/GHSA-5gmw-xhrv-c9v3), [GHSA-85c8-ppgw-ccpr](https://github.com/advisories/GHSA-85c8-ppgw-ccpr). |
| Runtime npm audit | PASS | `npm.cmd audit --omit=dev --json` exit 0, 0 package bị báo. Full audit nằm trong cây dev tooling, ghi tại `npm-audit.json` và `npm-audit-runtime.json`. Theo dõi cập nhật chuỗi Vitest/Tinypool và tám mục moderate ở công việc dependency riêng. |
| Source và scope | PASS | `git diff --check`; `rg` đối chiếu query chỉ ở repository. Service điều phối owner lock, receipt, transaction và version; FE gửi cùng field/header contract. Scope diff giữ W1. |

### Browser E2E trên bản cuối

`node (Join-Path $env:TEMP 'edumate-w1-review-20261214/browser-review.cjs')` với Chrome 158.0.8127.108 và Playwright Core 1.66.0. Log `browser-result.log`; ảnh `post-pending.png`, `patch-pending.png` và `stale-conflict.png`.

| Kịch bản | Status | Bằng chứng |
|---|---|---|
| 01 Đăng ký, đăng nhập | PASS | Truy cập /profile khi chưa đăng nhập chuyển đến login. Đăng ký hai tài khoản mô phỏng qua link UI và form. |
| 02 Tạo hồ sơ | PASS | POST 201, trường optional có thể null, timestamps UTC với tối đa 6 chữ số thập phân. |
| 03 Tải lại | PASS | Reload đọc đúng họ tên và mã số đã lưu. |
| 04 Cập nhật | PASS | PATCH 200, chuyên ngành, giới hạn 90 phút, khung EVENING. `createdAt` giữ nguyên và `updatedAt` tăng trong UTC. |
| 05 Chờ request | PASS | Hold POST và PATCH. Bảy ô nhập và nút lưu bị khóa. Submit lặp chỉ tạo một request, form mở lại sau thành công. |
| 06 Hai tab | PASS | Tab thứ hai nhận `409 STALE_INPUT` thật từ API. |
| 07 Giữ draft và đối chiếu | PASS | Tab thứ hai hiển thị snapshot mới nhất và giữ draft riêng. Xác nhận đối chiếu, lưu lại rồi reload thấy giá trị draft đã được lưu. |
| 08 Tạo hồ sơ khi mất phản hồi | PASS | POST đầu ghi và trả 201 ở server, harness chủ động drop response. Retry gửi cùng body và key, nhận snapshot 201 gốc. |
| 09 Cô lập tài khoản | PASS | Mỗi user đọc đúng hồ sơ và tùy chọn của mình. |
| 10 Logout/login lại | PASS | Đăng nhập lại từng user phục hồi đúng dữ liệu. |
| Response muộn khi đổi account | PASS | Giữ GET cũ của B, logout và đăng nhập A trong cùng SPA document. Browser nhận response cũ sau khi tải A, nội dung A vẫn đúng. |
| Mở thẳng URL đăng ký khi chưa đăng nhập | FAIL (baseline) | `node (Join-Path $env:TEMP 'edumate-w1-review-20261214/check-cold-register.cjs')` và `check-cold-register-baseline.cjs`. URL `/register?redirect=/profile` chuyển đến login trong 3/3 cold starts ở mỗi bản. Baseline build từ `git archive --format=tar -o <archive> 70cde8b FE` và `npm.cmd run build`, preview ở cổng 15174. Luồng đăng ký qua link UI ở bước 01 PASS. Theo dõi lỗi route W0 riêng. |

Các lượt QA ban đầu ghi lại lỗi PMD do trùng literal trước khi chỉnh test, lỗi harness PowerShell đọc body 404 trong lần chạy legacy đầu, và hai lỗi điều hướng/locator trong browser harness. Kết quả hiện tại là lần chạy đầy đủ sau các điều chỉnh. Log lần thử vẫn lưu cùng artifacts để đối chiếu. Suite cuối chạy trên MySQL 8.0.45; compose MySQL 8.4 **NOT RUN**. Chưa kiểm clock skew giữa nhiều JVM (**NOT RUN**).

### Kết quả lịch sử trên bản trước đợt review này

| Check | Status | Evidence |
|---|---|---|
| Service DB access boundary | PASS (static review) | Coordinator scan: `ProfileService` injects `StudentProfileRepository`/`CommandReceiptRepository`; query methods are in repository interfaces. |
| Backend/MySQL after repository refactor | PASS | Luna confirmed PowerShell `.\gradlew.bat --no-daemon clean check bootJar` PASS on isolated MySQL 8.0.45 V3. XML: 98 total, 42 integration, 0 failed/skipped/errors; Checkstyle, PMD, JaCoCo, schema validation, and `bootJar` pass. Includes profile bounds, concurrent POST (201/409), PATCH pessimistic lock/version (200/409), ownership, idempotency replay/hash-conflict tests. Jar contains repository interfaces; service has no SQL/JDBC. Current green archive `%TEMP%\edumate-w1-jpa-full-check-green-20261214`. |
| V2→V3 legacy smoke after refactor | PASS | Luna used isolated schema `edumate_upgrade_jpa_final` on loopback 33317. Started jar with Flyway target 2 and `SPRING_JPA_HIBERNATE_DDL_AUTO=none` only to register legacy user (one row; no profile table), removed overrides, then started final jar with normal schema validation. Boot UP, V3 with three migrations, legacy login, GET `404 PROFILE_REQUIRED`, POST `201`, GET readback and one profile row all verified. |

### Historical outcomes before repository refactor

These results were produced against the earlier implementation where `ProfileService` queried through `JdbcTemplate`. They are useful history, but do not validate backend behavior after refactor.

| Area | Historical status | Evidence |
|---|---|---|
| Backend full suite | PASS (pre-refactor) | Luna: `.\gradlew.bat --no-daemon clean check bootJar`; XML had 98 passed (42 integration), zero errors/failures/skips; Checkstyle, PMD, JaCoCo, `bootJar` PASS. Archive `%TEMP%\edumate-w1-full-check-green-20261214`. |
| V2→V3 upgrade | PASS (pre-refactor) | Luna: isolated schema `edumate_upgrade_w1` on loopback 33317; boot target 2, register legacy account, reboot with normal Flyway, verify V3, legacy login, GET `404 PROFILE_REQUIRED`, POST `201`, GET round-trip. |
| W0 override-negative guard | PASS (historical targeted run) | Luna: targeted `BackendIntegrationTests.migrationsSeedRolesAndRegistrationStoresOnlyHash` on isolated MySQL server `127.0.0.1:33318`, `DB_URL`→`edumate_test`, Spring datasource override→`app_test`; expected abort in `@BeforeEach`; seeded user and role each remained count 1. This intentional test failure proves guard before cleanup. Archive `%TEMP%\edumate-w0-override-negative-20261214`; independent of the repository-interface refactor. |
| FE automated checks | PASS | Terra: `npm.cmd ci` (before App.vue fix), then type-check, tests (15 files/54 tests including AppShell integration), build PASS after mount fix. `npm audit` reported 10 advisories (8 moderate, 2 critical); lockfile unchanged. |
| Browser/API core flow | PASS | Terra: `node (Join-Path $env:TEMP 'edumate-w1-browser\run.cjs')`, Chrome 158.0.8127.108. Synthetic users registered through auth API; profile create, reload, update, logout/login; two-tab stale conflict retained draft; A/B isolation; simulated network abort feedback. Direct unauthenticated `/profile` redirected to `/login?redirect=/profile`. Screenshot `%TEMP%\edumate-w1-browser\stale-conflict.png`. |
| Browser validation | PASS | Set target to 29, submit emitted zero POST requests; reload confirmed no profile/persisted change. |
| Late account response | NOT VERIFIED end-to-end | FE unit test covers it. Browser held A GET with `route.fetch`, switched page to B, then navigation aborted A response before the app consumed it; B remained intact. |

### Current acceptance status

W1 review gates đạt theo các lượt chạy mới. Đề xuất **READY FOR REVIEW**. User acceptance **PENDING**. Lỗi deep link đăng ký W0 và advisories dev tooling được theo dõi riêng.
