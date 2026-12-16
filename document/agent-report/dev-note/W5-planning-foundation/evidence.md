# Evidence

[Chỉ mục](../W5-planning-foundation.md) · [Test Report](test-plan-report.md).

## Phát hiện và xử lý trong triển khai

1. Kế hoạch dùng lệnh Maven nhưng backend thực dùng `build.gradle.kts` và `gradlew.bat`: dùng Gradle theo CI hiện hành.
2. ID session ban đầu lệch UUID/BIGINT: thống nhất engine/protected allocations với persistence numeric logical IDs.
3. Unregistered Session adapter có thể khiến luồng archive cũ bỏ qua session thật: chuyển sang bean đọc thực, capability READ_ONLY và chặn INTEGRATED.
4. Ongoing unchecked allocation vẫn chiếm demand; reservation phải kiểm `endAt > now`, gồm cả session đã bắt đầu. End bằng cutoff không còn outstanding.
5. Ghi UTF-8 qua PowerShell 5 có thể thêm BOM hoặc đổi chuỗi Unicode: kiểm diff/compile và sửa bằng UTF-8 không BOM; kết quả retest ở Test Report.
6. Clock cố định chưa đủ cho fixture SQL: Hibernate bind Instant theo UTC, nhưng `Timestamp.from(Instant)` qua JdbcTemplate dùng timezone JVM. Đổi DATETIME fixture sang LocalDateTime UTC và thêm assert Instant đọc lại qua JPA; cả lượt focused và full cuối đã PASS.

Independent source review: Luna đọc toàn bộ `PlanningEngine`, `PlanningFallback` và `PlanningEngineTest` theo W5-01–04, không có finding được xác nhận trong phạm vi đó. Đây là source review, không phải một lượt chạy test độc lập.

## Phạm vi file đã đổi

Manifest local `BE/EduMate/EduMate/build/w5-changed-files.txt` liệt kê 33 file backend và phần tài liệu W5 được thay đổi trong lượt này. Nhóm thay đổi:

| Files | Lý do |
|---|---|
| `planning/` — 17 Java files và V7 migration | Persistence foundation, pure engine, live snapshot, read API, real Session provider |
| `CourseArchiveDependencyProvider`, `ProviderCourseArchiveImpactReader`, `CourseService`, `application.yml` | Capability READ_ONLY và owner lock cho impact; không cho cấu hình né Apply gate |
| `AcademicTaskRepository` | Owner-scoped eligible demand query trên repository interface |
| 7 test files W5 | Rule boundaries, stable identity/diff, constraints/upgrade, API security, snapshot/time/race |
| `BackendIntegrationTests`, `CourseProviderIntegrationTest`, `ProviderCourseArchiveImpactReaderTest` | Migration count V7 và regression theo provider thật/capability mới |
| W5 plan index/Evidence/Test Plan và note index + 6 sections | Liên kết quyền triển khai, kế hoạch và kết quả thực tế |

SHA-256 của manifest paths + bytes 33 file backend trước full rerun: `e474b7babfa96db21ab7c8c47c7f7fee23f12bddb3873365e299b9a211ef209c`. Không thay approved requirements, FE hoặc W6 plan đã có sẵn.

Static review PASS: scan toàn bộ main Java không thấy `JdbcTemplate`, `EntityManager`, `createQuery`, `createNativeQuery` hoặc `@Query` ngoài repository interfaces. Không còn BOM hay lint suppression mới trong W5 Java. `git diff --check` PASS (Git chỉ cảnh báo quy đổi LF/CRLF theo cấu hình Windows).

## Môi trường kiểm chứng

MySQL `mysql:8.4` trong container riêng `edumate-w5-mysql`, binding `127.0.0.1:13375`; catalog `edumate_test` cho suite và `app_test` cho upgrade. Credential/key sinh tại máy và lưu trong `.env.w5-verification` đã được ignore; không chép vào báo cáo.

Datasource initializer của repo kiểm DB_URL, Spring datasource đã resolve và metadata/catalog của kết nối thật trước khi Flyway/JPA/fixture hoạt động. Không dùng DB demo.

Sau kiểm chứng đã dừng container test bằng `docker stop edumate-w5-mysql`; dữ liệu/report local được giữ để đối chiếu, không để MySQL kiểm thử tiếp tục chạy. Local env đã được `git check-ignore` xác nhận ignored. Kiểm tra liên kết Markdown tương đối trong toàn bộ note và các plan file đã sửa: không có link hỏng.


## Finding fixes 2026-12-16

Fallback subtracts newly created allocations before processing each interval, preserving the 15-minute break across preference boundaries. With free time 11:00-14:00, budget 120 and near/far demands 120/60, Generate returns 11:00-12:00 and 12:15-13:15 for the near task; validation rejects a 60/60 candidate. The validator rejects pinned or checkedIn flags unless the allocation matches a protected snapshot allocation in full. Tests also cover an altered allocation with the same ID and legitimate frozen allocations. Integrated Generate/Apply and database workflows were not verified in this check.


## Latest fallback verification 2026-12-16

The exact ANY and MORNING preference regressions both failed on the pre-fix fallback and passed on the restored implementation. A clean full gate ran with a separate MySQL 8.4.9 container on 127.0.0.1:13376 and freshly created edumate_test and app_test catalogs. The W5 V6-to-V7 upgrade test passed; the W4 upgrade test was skipped because its separate URL was not supplied. Fallback SHA-256 at the gate was `2fb57f42e0926b105031de14691d0899b16f1f5b0bbf7041637249c952648ea5`. The container was stopped after the run. See the test report for commands and limitations.

The root cause was splitting free intervals at preference boundaries, which could prevent an otherwise feasible one-hour session. Free intervals now remain whole; preference boundaries supply additional candidate start times while retaining each interval end. Two deterministic greedy passes per task and day compare allocated minutes, using preference only to break equal-capacity ties.
