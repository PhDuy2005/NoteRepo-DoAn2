# Root Requirements

[Chỉ mục](../W5-planning-foundation.md) · [Nguồn và phạm vi W5](../../dev-plan/W5-planning-foundation/requirements.md).

Triển khai theo W5-01–05 đã ghi APPROVED ngày 2026-12-16 trong [ADR kế hoạch](../../dev-plan/W5-planning-foundation/minor-adr.md). Yêu cầu người dùng trong lượt này cấp quyền triển khai W5, không sửa nội dung approved requirements và không cấp quyền commit.

Các boundary cần kiểm chứng: immutable revisions/allocation, owner isolation, BR-PLAN-001–008, reservations không credit effort, archive đọc session thật và chặn khi chưa có workflow Apply an toàn. D-09 chỉ hoàn tất từng phần ở W5; atomic Apply/replay/rollback thuộc W6. Check-in và actual ledger thuộc W8.
