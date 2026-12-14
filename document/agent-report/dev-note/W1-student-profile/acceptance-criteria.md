# W1 — AC (dev-note)

Acceptance criteria gốc và nội dung chi tiết: [W1 dev-plan AC](../../dev-plan/W1-student-profile/acceptance-criteria.md).

| Gate | Trạng thái hiện tại |
|---|---|
| Repository interfaces sở hữu query và persistence methods | PASS, source scan và MySQL trên bản cuối. |
| Authentication/ownership và validation | PASS, gồm 401/JWT, USER/ADMIN, payload owner, defaults, giới hạn và PATCH null/omission. |
| Version, concurrency, idempotency và atomicity | PASS, gồm POST cùng/khác key, PATCH cùng version, replay snapshot cũ và đọc lại sau lỗi. |
| Fresh migration và V2→V3 với tài khoản legacy | PASS, MySQL cô lập 8.0.45, Flyway và schema validation. |
| W0 datasource override-negative guard | PASS (historical targeted run), sentinel được giữ; độc lập với repository-interface refactor. |
| FE và browser | PASS, 65 test và 10/10 kịch bản browser trên bản cuối. GET cũ của B đến sau khi đã chuyển sang A trong cùng SPA, nội dung A giữ đúng. |
| Deep link đăng ký W0 | FAIL trên cả baseline và bản cuối. Luồng đăng ký qua link login PASS. Theo dõi riêng. |
| Audit runtime/dev tooling | Runtime PASS với 0 phát hiện. Full audit FAIL do 10 mục dev tooling, theo dõi riêng. |
| User acceptance implementation W1 | **PENDING** user review. |

Xem [Test Report](test-plan-report.md) để đối chiếu lệnh, artifacts và phạm vi runtime.
