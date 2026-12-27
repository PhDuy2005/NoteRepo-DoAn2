# Root Requirements

[Chỉ mục](../W11-e2e-evaluation.md) · [Nguồn T00–T01](../../dev-plan/W11-e2e-evaluation/test-plan-report.md) · [BR-PLAN và E01–12](../../../approved-application-docs/system-design/07-evaluation-strategy.md)

Chỉ đạo Phase 1 giới hạn ở harness offline, dữ liệu tổng hợp, khôi phục, oracle độc lập, mutation và kiểm kê. Phạm vi xác minh sản phẩm là Generate deterministic, gồm từ chối trước admission khi không có task và draft rỗng khi hết capacity. Kiểm E3/E4 qua transport giả lập local chỉ phục vụ parity. [R01](../../dev-plan/W11-e2e-evaluation/minor-adr.md) thay đổi cách phân nhóm phép đo về sau. Không có quyền chạy provider thật hay thay đổi mặc định sản phẩm.
