# W1 — DD (Detail Design, dev-note)

Design intent và contract chi tiết ở [W1 dev-plan DD](../../dev-plan/W1-student-profile/detail-design.md). Implementation shape hiện hành được kiểm tra tĩnh ngày 2026-12-14:

- `StudentProfileRepository` và `CommandReceiptRepository` mở rộng `JpaRepository`; runtime persistence methods/queries được khai báo trên repository interfaces.
- `StudentProfileRepository.lockOwner` giữ owner-row lock bằng native scalar query giới hạn trong repository. `findByOwnerForUpdate` dùng JPQL với `PESSIMISTIC_WRITE`.
- Receipt lookup dùng derived query theo owner + operation + idempotency key.
- `StudentProfile`/`CommandReceipt` là JPA entities; domain/value mapping được tách khỏi service DTO.
- `ProfileService` nhận hai repository interfaces, map response và sở hữu transaction boundary. Không còn SQL, JPQL, `JdbcTemplate` hoặc `EntityManager` query trực tiếp trong service theo static scan coordinator.
- Controller giới hạn role USER, lấy owner từ `CurrentUser.id`; DTO/API semantics và transaction/replay details xem plan DD.

Source review và backend/MySQL runtime verification sau refactor đều PASS; chi tiết ở [Test Report](test-plan-report.md). User acceptance còn pending review cuối.
