# W1 — Minor ADR (dev-note)

## ADR-W1-N01 — Rehome implementation outcomes to dev-note

- **Status:** Adopted 2026-12-14.
- **Decision:** `dev-plan` keeps intended scope/design/baseline/planned checks; `dev-note` is authoritative for implementation status, actual results and remaining defects.
- **Reason:** Avoid parallel or stale PASS/FAIL reports across planning documents.
- **Effect:** W1 plan links here; historical results are explicitly labeled pre-refactor.

## ADR-W1-N02 — Repository-only database queries

- **Status:** Required by user 2026-12-14.
- **Decision:** All database access is through repository interfaces; services contain no SQL/JdbcTemplate/ORM queries.
- **Reason:** The initial `ProfileService` implementation was not accepted by the user.
- **Effect:** Static review and post-refactor backend verification pass; user acceptance remains pending review.

## ADR-W1-N03 — W1 profile timestamps use the application clock

- **Status:** Adopted as an implementation deviation, assessed 2026-12-14; approved requirements and the dev-plan remain unchanged.
- **Nguồn thiết kế:** Trình tự triển khai mục 3 trong W1 Detail Design ghi `UTC_TIMESTAMP(6)` và serialize UTC instant.
- **Observed implementation:** `StudentProfile` and `CommandReceipt` assign `Instant.now().truncatedTo(ChronoUnit.MICROS)` in their persist/update lifecycle methods. Their mapped Java type is `Instant`; V3 columns are MySQL `DATETIME(6)`. Serialization is represented as `Instant` at the API boundary.
- **Architecture evidence:** Existing `User` entity also assigns `Instant.now()` in `@PrePersist`/`@PreUpdate`, so W1 follows the application's established clock ownership. Profile/receipt add truncation because W1 requires microsecond precision and the schema stores six fractional digits.
- **Decision:** Keep application-generated timestamps. `Instant.now()` is UTC-based and truncation preserves microsecond precision. No native query is added solely to invoke the database clock.
- **Clock semantics and limitation:** `UTC_TIMESTAMP(6)` would use the database host's clock; the chosen implementation uses the application JVM host's clock. This keeps W1 aligned with existing entity lifecycle behavior, but timestamps can reflect JVM clock skew and need not match database-generated timestamps exactly. The design assumes application hosts have synchronized clocks; this is not a database-clock guarantee.
- **Effect:** This records a code/design deviation, not a change to approved requirements. Test results and remaining verification limits are in the [Test Report](test-plan-report.md); user acceptance remains pending.

## ADR-W1-N04 — Giữ presence và kiểu JSON khi bind POST/PATCH

- **Trạng thái:** Lựa chọn triển khai cho F-04 ngày 2026-12-14. User acceptance đang chờ review.
- **Quyết định:** Controller nhận `CreateProfileRequest` hoặc `UpdateProfileRequest`. Jackson bind payload vào biểu diễn JSON nội bộ để phân biệt trường vắng mặt, giá trị `null`, chuỗi và số nguyên. Luồng nghiệp vụ dùng `ProfileValues` sau validation và trả `ProfileResponse`.
- **Lý do:** Bind sớm vào scalar DTO thông thường có thể mất thông tin presence hoặc ép kiểu. Hash POST dùng JSON gốc sắp xếp key để receipt cũ vẫn replay được. Validation giá trị chạy sau bước kiểm tra receipt hoặc version để bảo toàn thứ tự lỗi hiện hành. Vì vậy request dùng validation thủ công, còn domain kiểm tra invariants cho mọi điểm tạo hoặc cập nhật.
- **Hệ quả:** Bỏ trường, gửi `null` và gửi giá trị mặc định có thể cho ra hash khác nhau. PATCH giữ trường bị bỏ qua và xóa trường tùy chọn khi nhận `null`. Chi tiết kết quả ở [Test Report](test-plan-report.md).
