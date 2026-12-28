# Root Requirements

## Phase 3.1 · T04

Owner duyệt base `52f822c` cho T04 offline ngày 28/12/2026. Phạm vi là hành trình UI trên FE, BE và MySQL, kiểm tra revision qua API và dữ liệu lưu, cùng hai nhánh pin xung đột và bỏ draft. [T04 đã duyệt](../../dev-plan/W11-e2e-evaluation/test-plan-report.md#các-bước-và-kết-quả-mong-đợi) · [AC03 và EXPL-01](../../dev-plan/W11-e2e-evaluation/acceptance-criteria.md).

[Chỉ mục](../W11-e2e-evaluation.md) · [Nguồn T00–T01](../../dev-plan/W11-e2e-evaluation/test-plan-report.md) · [BR-PLAN và E01–12](../../../approved-application-docs/system-design/07-evaluation-strategy.md)

Chỉ đạo Phase 1 giới hạn ở harness offline, dữ liệu tổng hợp, khôi phục, oracle độc lập, mutation và kiểm kê. Phạm vi xác minh sản phẩm là Generate deterministic, gồm từ chối trước admission khi không có task và draft rỗng khi hết capacity. Kiểm E3/E4 qua transport giả lập local chỉ phục vụ parity. [R01](../../dev-plan/W11-e2e-evaluation/minor-adr.md) thay đổi cách phân nhóm phép đo về sau. Không có quyền chạy provider thật hay thay đổi mặc định sản phẩm.

## Phase 2

Theo [T02–T03 và tích hợp liên quan](../../dev-plan/W11-e2e-evaluation/test-plan-report.md) và [E13–E29](../../../approved-application-docs/system-design/07-evaluation-strategy.md), kiểm fault, deadline, Apply, BR-USER-001–005, BR-PROGRESS-001–004, protected, owner và privacy. Phạm vi owner giao ngày 28/12/2026 là backend offline. Tái dùng kiểm tra tích hợp thuộc T09 khi cần cho hai bước này. Chưa thực hiện T09 toàn bộ, UI, benchmark hay thay đổi production.
