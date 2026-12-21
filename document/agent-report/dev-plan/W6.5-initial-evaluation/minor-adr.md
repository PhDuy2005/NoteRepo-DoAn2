# Minor ADR

[Chỉ mục W6.5](../W6.5-initial-evaluation.md) · [Nguồn yêu cầu](requirements.md)

| ID và trạng thái | Câu hỏi, phương án và hệ quả |
|---|---|
| W6.5-PLAN · DRAFT | Owner review scope, AC và kế hoạch trước khi triển khai. Trạng thái kế hoạch và nghiệm thu Gate B được ghi riêng. [Quy trình repo](../../../../AGENTS.md) |
| W6.5-01 · KẾ THỪA | Baseline nào để đánh giá? Giữ WORKFLOW mặc định, dùng config của bốn strategy hiện hành, W5 floor bắt buộc, 55/60s, tối đa ba repair và tối đa hai subagent/run. Áp dụng các giới hạn đã được owner chấp nhận tại W6.2-CLOSE-01. [D-08, D-14–D-17, owner 2026-12-20](../../../approved-application-docs/system-design/08-decision-register.md) · [W6.2-P2-01 và W6.2-CLOSE-01, owner 2026-12-21](../../dev-note/W6-generation.md#w62-final-closure--owner-decision) |
| W6.5-02 · ĐỀ XUẤT | Đo chất lượng mềm thế nào khi D-07 mở? Đề xuất báo riêng preferred mutable minutes / allocated mutable minutes và số session mutable trên từng task có phân bổ, kèm minutes/session và mẫu số. Khóa phiên bản công thức trước lượt đo; mẫu số 0 ghi N/A. So sánh từng chỉ số; phương án tổng hợp bằng trọng số hoặc xếp hạng cần owner chốt. [D-07 và chiến lược đánh giá](../../../approved-application-docs/system-design/07-evaluation-strategy.md) |
| W6.5-03 · ĐỀ XUẤT | Dùng ngân sách nào cho pilot so sánh? Đề xuất dùng product budget đang có hiệu lực cho từng strategy, cùng workload và trần chung, ghi config/hash. Benchmark ngân sách tương đương đầy đủ thuộc W11. W6.4-02/03/04 vẫn mở; nếu thử budget khác, báo nhóm thử riêng và giữ chính sách production hiện hành. [Handoff W6.4](../../dev-note/W6-generation/handoff-W6.4.md) · [W6.4 ADR](../W6.4-multi-agent/minor-adr.md) |
| W6.5-04 · OPEN | Provider/model đủ điều kiện chạy cặp và có telemetry đến đâu? Đề xuất xác định endpoint/model, khả năng native tool và giới hạn quan sát theo từng provider khi chuẩn bị môi trường. Nếu chỉ quan sát adapter, giữ phần server-side NOT VERIFIED. [D-16](../../../approved-application-docs/system-design/08-decision-register.md#d-16---native-tool-calling---accepted) · [Test Plan T3](test-plan-report.md#test-plan) |
| W6.5-05 · OPEN nếu audit xác nhận | Xử lý nhiều ACTIVE revision trên DB được chọn thế nào? Đề xuất audit chỉ đọc trước. Nếu vi phạm còn tồn tại, ghi DB target, ảnh hưởng và phương án phục hồi; quyết định giữ revision và sửa dữ liệu cần owner duyệt. [Audit lịch sử](evidence.md) |

Các điểm D-13 còn mở về retention, backup/provider deletion và public deployment tiếp tục giữ trạng thái trong decision register. Gate B W6.5 đánh giá privacy/provenance của luồng Generate trong môi trường đã ghi. [D-13](../../../approved-application-docs/system-design/decisions/D-13-data-privacy-lifecycle.md)
