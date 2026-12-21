# Root Requirements

## W6.4

W6.4 implementation status and evidence are recorded in the [W6.4 test report](test-plan-report.md#w64) against the [approved W6.4 requirements](../../dev-plan/W6.4-multi-agent/requirements.md). Product requirements remain unchanged.

[Index](../W6-generation.md). Trace [requirements](../../dev-plan/W6-generation/requirements.md), [AC](../../dev-plan/W6-generation/acceptance-criteria.md), and [implementation contract](../../dev-plan/W6-generation/implementation-contract.md). Generate must validate, Apply must be explicit, and archive must be atomic and owner scoped.

## W6.3

Nguồn phạm vi triển khai là [R1–R9 của kế hoạch W6.3 đã được owner duyệt ngày 2026-12-21](../../dev-plan/W6.3-single-agent/requirements.md) và [ADR 01–06](../../dev-plan/W6.3-single-agent/minor-adr.md). Kết quả lần này bổ sung đường `SINGLE_AGENT` và Budget Planner vào Generate hiện hành. `MULTI_AGENT` chỉ có hợp đồng ngân sách mô phỏng, W6.4 mới bổ sung điều phối thực tế. [Ma trận nghiệm thu W6.3](acceptance-criteria.md#w63) đối chiếu kết quả từng yêu cầu, bao gồm bảo toàn W5, Apply tường minh, policy lịch sử, D-13, FE/SSE và giới hạn kiểm chứng provider. Các giới hạn đã được owner chấp nhận ở [W6.2-CLOSE-01](../W6-generation.md#w62-final-closure--owner-decision) vẫn áp dụng. Gate B v2 thuộc W6.5.

## W6.2

Phạm vi áp dụng theo [Root Requirements W6.2](../../dev-plan/W6.2-shared-harness/requirements.md) và quy tắc nghiệp vụ đang chạy của W5. [AC W6.2](acceptance-criteria.md#w62) đối chiếu kết quả triển khai với từng yêu cầu.
