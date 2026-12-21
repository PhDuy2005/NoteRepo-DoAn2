# Root Requirements

[Chỉ mục W6.3](../W6.3-single-agent.md) · [Tiêu chí nghiệm thu](acceptance-criteria.md)

## Yêu cầu đã duyệt áp dụng cho Generate

| ID | Ràng buộc | Nguồn |
|---|---|---|
| R1 | Dùng chung snapshot, quy tắc, verifier, worker, fallback và vòng đời bản nháp. Chọn qua `edumate.planning.strategy`, mặc định `WORKFLOW`. Chốt strategy và policy khi nhận run. Không thêm bộ định tuyến tự động hay nút chọn strategy trên FE. | [FR-PLAN-006](../../../approved-application-docs/functional-requirement/planning-generation.md#fr-plan-006), [D-14, D-17](../../../approved-application-docs/system-design/08-decision-register.md) |
| R2 | Model chọn tool và quyết định submit. Ứng dụng điều khiển vòng lặp Spring AI native, giới hạn quyền, kiểm tra đối số, tách system/user, giữ cặp yêu cầu và kết quả tool. Retry theo chuỗi cố định của Java chưa đáp ứng Single-Agent. | [D-12, D-16](../../../approved-application-docs/system-design/08-decision-register.md), [kiến trúc §1–3](../../../approved-application-docs/system-design/05-agent-architecture.md) |
| R3 | Một lần sinh và tối đa ba lần sửa trên toàn run. Từ `acceptedAt`, 55 giây cho cả queue, snapshot, model, tool và sửa lịch, 60 giây cho toàn bộ xử lý backend. Bỏ kết quả muộn. Đo riêng mục tiêu hiển thị 60 giây với tối đa 10 môn, 25 task. | [FR-PLAN-003](../../../approved-application-docs/functional-requirement/planning-generation.md#fr-plan-003), [NFR-PERF-01](../../../approved-application-docs/requirements_analysis.md), [D-08](../../../approved-application-docs/system-design/08-decision-register.md) |
| R4 | Java kiểm tra toàn bộ lịch đã ghép với phiên được bảo vệ. Giữ hạn nộp, giới hạn ngày, khoảng nghỉ, nhu cầu sau dự trữ tuần khác, ưu tiên, cảnh báo và lý do có căn cứ. Khi lỗi hoặc hết ngân sách, cứu phương án đã xác minh, rồi mới xét W5 đã kiểm tra hoặc thất bại an toàn. | [FR-PLAN-001–005](../../../approved-application-docs/functional-requirement/planning-generation.md), [BR-PLAN-001–008](../../../approved-application-docs/business-rule/scheduling-rules.md), [kiến trúc §4–6](../../../approved-application-docs/system-design/05-agent-architecture.md#4-deterministic-constraint-validator) |
| R5 | Tách lifecycle khỏi outcome. Ghi chiến lược yêu cầu và thực chạy, nguồn gốc, phiên bản, lý do dừng và mức sử dụng. Bảo toàn idempotency, owner, SSE, kiểm tra dữ liệu hiện hành trước publish và Apply. Chỉ sinh viên được Apply tường minh. | [D-10, D-17](../../../approved-application-docs/system-design/08-decision-register.md), [hợp đồng W6](../W6-generation/implementation-contract.md#protocol), [NFR-REL-01, AI-01/02, EXPL-01](../../../approved-application-docs/requirements_analysis.md) |
| R6 | Cùng chính sách tối thiểu hóa dữ liệu cho OpenAI-compatible và Ollama. Chỉ gửi dữ kiện cần thiết đã thay định danh. Không cho model truy vấn DB, đổi owner, đọc bí mật, gọi mạng qua tool, ghi dữ liệu hay Apply. Ghi nhận tool thực thi và kiểm chứng riêng từng provider. | [D-13](../../../approved-application-docs/system-design/decisions/D-13-data-privacy-lifecycle.md), [D-16](../../../approved-application-docs/system-design/08-decision-register.md#d-16---native-tool-calling---accepted), [kiến trúc §7](../../../approved-application-docs/system-design/05-agent-architecture.md#7-security-and-explainability) |
| R7 | Tách strategy, điều phối, transport và persistence. Mọi truy vấn runtime nằm trên repository interface. Service điều phối nghiệp vụ và transaction. Không giữ transaction trong lúc chờ model. | [NFR-MAINT-01](../../../approved-application-docs/requirements_analysis.md), [AGENTS.md](../../../../AGENTS.md), [worker hiện hành](evidence.md) |

## Bổ sung được owner duyệt cho kế hoạch ngày 2026-12-21

| ID | Ràng buộc trong W6.3 | Nguồn |
|---|---|---|
| R8 | SINGLE_AGENT được chạy tối đa 12 bước và phải phát hiện khả năng lặp. Giữ tối đa một tool mỗi lượt model, các hạn 55/60 giây và giới hạn sửa của R3. | [W6.3-02, W6.3-05](minor-adr.md) |
| R9 | Budget Planner dùng chung cho DETERMINISTIC, WORKFLOW, SINGLE_AGENT và MULTI_AGENT. Tính giới hạn theo strategy từ cùng policy của run. Kiểm thử hợp đồng của cả bốn trong W6.3, giữ nguyên phân kỳ điều phối MULTI_AGENT. | [W6.3-06](minor-adr.md), [D-08, D-15, D-17](../../../approved-application-docs/system-design/08-decision-register.md) |

## Phạm vi và các điểm lệch tài liệu

- [Roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md) xếp cả ba chiến lược vào W6.3. Theo [W6.2-D01](../W6.2-shared-harness/minor-adr.md) và [closure](../../dev-note/W6-generation.md#w62-final-closure--owner-decision), hai baseline đã có. Giữ `DETERMINISTIC` dùng W5, không gọi model và `WORKFLOW` do Java điều khiển. Chỉ mở thêm `SINGLE_AGENT`.
- [W6.2-P2-01](../../dev-note/W6-generation/minor-adr.md) ngày 2026-12-21 giữ ngưỡng loại `PRIORITY_BELOW_FALLBACK` dù §4 kiến trúc còn gọi là đề xuất. Giữ verifier hiện hành, kể cả biên kết thúc đúng deadline. Khác biệt với chữ “trước” trong BR-PLAN-004 vẫn cần xử lý riêng nếu đổi nghiệp vụ. Không tự chốt lại quy tắc trong phase này.
- [W6.2-CLOSE-01](../../dev-note/W6-generation.md#w62-final-closure--owner-decision) giữ giới hạn đã được chấp nhận về chờ khóa, thời điểm MySQL xác nhận commit và khả năng mất trace expiry. W6.3 phải giữ các chốt kiểm tra hạn hiện có.
- Theo [phân kỳ W6](../W6-generation.md) và [chiến lược đánh giá](../../../approved-application-docs/system-design/07-evaluation-strategy.md#w6-initial-comparison-and-w11-full-benchmark), W6.4 phụ trách Supervisor, Planner, Critic và chạy song song. W6.5 tổng hợp canary thật, corpus so sánh, E2E và Gate B. W9 tái lập lịch, W11 benchmark đầy đủ. W6.3 chuẩn bị và thử canary riêng cho Single-Agent khi có môi trường. Không thay UI, archive, API công khai, chính sách retention hoặc trọng số chất lượng.
