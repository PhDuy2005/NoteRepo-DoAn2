# W1 — Ghi nhận triển khai hồ sơ sinh viên

**Cập nhật:** 2026-12-14 · **Trạng thái:** F-01 đến F-06 đã xử lý. Đề xuất **READY FOR REVIEW**. User acceptance **PENDING**. Kết quả trước đợt review được lưu trong phần lịch sử của [Test Report](W1-student-profile/test-plan-report.md).

## Chỉ mục W1 dev-note

- [Root Requirements](W1-student-profile/requirements.md)
- [DD — Detail Design](W1-student-profile/detail-design.md)
- [Evidence](W1-student-profile/evidence.md)
- [AC — Acceptance Criteria](W1-student-profile/acceptance-criteria.md)
- [Test Plan/Report](W1-student-profile/test-plan-report.md) — báo cáo kết quả thực tế duy nhất.
- [Minor ADR](W1-student-profile/minor-adr.md)

Nguồn kế hoạch: [W1 dev-plan](../dev-plan/W1-student-profile.md). Test Plan gốc ở [plan Test Plan/Report](../dev-plan/W1-student-profile/test-plan-report.md); kết quả cập nhật chỉ ghi ở note này.

## Kết quả xử lý findings

| Finding | Kết quả | Kiểm chứng |
|---|---|---|
| F-01 | Khóa form trong lúc lưu, giữ draft khi conflict, retry create dùng cùng key với payload cũ. | PASS với deferred tests và browser. |
| F-02 | Tách profile theo controller, service, repository và domain. | PASS source review, JPA discovery và Gradle check. |
| F-03 | Chuyển entity fields về private, xác thực domain trước khi chuyển kiểu, giữ domain transition rõ ràng. | PASS 3 unit test domain và MySQL integration. |
| F-04 | Request DTO giữ presence và kiểu dữ liệu khi bind, response DTO phẳng. | PASS checks về null, mặc định, unknown fields, numeric validation và hash/replay. Xem [ADR-W1-N04](W1-student-profile/minor-adr.md#adr-w1-n04--giữ-presence-và-kiểu-json-khi-bind-postpatch). |
| F-05 | Transport giới hạn các trường được ghi và test JSON, headers, lỗi, nullable response. | PASS frontend suite. |
| F-06 | Ghi nhận W1 dùng đồng hồ JVM, UTC và microsecond. | PASS source review và kiểm tra timestamp trong browser. Xem [ADR-W1-N03](W1-student-profile/minor-adr.md#adr-w1-n03--w1-profile-timestamps-use-the-application-clock). |

Lỗi deep link đăng ký W0 tái hiện ở baseline và bản cuối. Full npm audit còn phát hiện trong cây dev tooling, trong khi runtime audit báo 0. Xem [Test Report](W1-student-profile/test-plan-report.md) để biết bằng chứng và giới hạn kiểm chứng.
