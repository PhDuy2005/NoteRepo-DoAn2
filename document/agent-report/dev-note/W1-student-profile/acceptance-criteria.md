# W1 — AC (dev-note)

Acceptance criteria gốc và nội dung chi tiết: [W1 dev-plan AC](../../dev-plan/W1-student-profile/acceptance-criteria.md).

| Gate | Trạng thái hiện tại |
|---|---|
| Database query/persistence methods được khai báo trên repository interfaces; service không query trực tiếp | Source review PASS sau refactor; backend/MySQL verification PASS theo suite hiện hành. |
| Backend checks, API ownership/version/replay/concurrency | PASS trên repository implementation; xem current run trong Test Report. |
| V2→V3 migration với tài khoản legacy | PASS sau refactor trong isolated schema; xem Test Report. |
| W0 datasource override-negative guard | PASS (historical targeted run), sentinel được giữ; độc lập với repository-interface refactor. |
| FE checks và browser core flow/field validation | PASS trên runtime snapshot trước backend refactor; chưa phải browser E2E xác minh post-refactor backend. Late response end-to-end chưa chứng minh (browser navigation hủy request). |
| User acceptance implementation W1 | **PENDING** user review. |

Statuses refer only to the cited execution snapshot. Do not infer that a passing pre-refactor suite validates current backend code.
