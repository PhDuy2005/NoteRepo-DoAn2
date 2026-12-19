# Root Requirements

[Chỉ mục](../W6-generation.md)

Nguồn: [Roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md), [UC05/06](../../../approved-application-docs/use-case/use-cases.md), [BR](../../../approved-application-docs/business-rule/business-rules.md), [domain](../../../approved-application-docs/system-design/02-domain-model.md), [database](../../../approved-application-docs/system-design/03-database-design.md), [API](../../../approved-application-docs/system-design/04-api-contract.md), [agent](../../../approved-application-docs/system-design/05-agent-architecture.md), [decision register](../../../approved-application-docs/system-design/08-decision-register.md), [D-09](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md).

| Nguồn | Phạm vi và thẩm quyền |
|---|---|
| UC05 | Đọc profile, availability, tasks; four strategies under D-14–D-17; lịch là Draft; cảnh báo quá tải/no eligible tasks. |
| UC06 | Sinh viên xem lịch/thống kê/cảnh báo và xác nhận Apply trước khi có hiệu lực. |
| BR-PLAN-001–008 | Ràng buộc busy/overlap, cap, độ dài, deadline, chia task, ưu tiên, nghỉ và bảo vệ allocations. Các cách diễn giải còn mở phải chốt ADR. |
| FR-PLAN, BR-USER, BR-PROGRESS | Lập lịch không giảm remaining; owner isolation; không sửa dữ liệu task qua model; giữ history/pin theo policy được chốt. |
| Roadmap W5/W6 | Ranh giới milestone và [Gate B v2](acceptance-criteria.md), bao gồm lịch hợp lệ, human Apply, fallback và bằng chứng bốn strategy. |
| D-09 approved 2026-12-15 | Ongoing chặn archive; history/check-in giữ nguyên; future unchecked kể cả pin chỉ bỏ qua revision được xác nhận Apply; stale, rollback và replay nguyên tử. |

**Trạng thái:** approved requirements là nguồn hành vi; system-design chứa đề xuất cần review. W4-01–07 đã duyệt chỉ trong W4, không duyệt toàn bộ D-04–D-07. D-09 không duyệt correction check-in.

W6 tích hợp GENERATE/REVIEW/APPLY và discard. REPLAN của W9, manual edit của W7, check-in của W8, explanation đầy đủ W10 ngoài scope. Không dùng UI mock làm bằng chứng backend đã tích hợp.

