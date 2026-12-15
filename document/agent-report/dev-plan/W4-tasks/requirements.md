# Root Requirements

[Chỉ mục](../W4-tasks.md)

W4-01–07 đã duyệt; Phase C đã bàn giao local verification. W4-QA01 cho phép tạm hoãn T07 chưa chạy. Astra chỉ điều phối/review, Terra/Luna thực thi; cap3 toàn W4. Phê duyệt plan không sửa approved product requirements.

| ID | Nguồn và trạng thái | Phạm vi W4 |
|---|---|---|
| R1 | [UC-04](../../../approved-application-docs/use-case/use-cases.md), [FR-TASK-002](../../../approved-application-docs/functional-requirement/course-task-management.md#fr-task-002), MUST đã duyệt | Tạo/sửa/archive task; tên, môn, loại Assignment/Project/Quiz-Exam/Khác, deadline ngày giờ, effort, importance1–5 bước0,1; tạo deadline tương lai. Không hard delete. |
| R2 | [FR-TASK-003](../../../approved-application-docs/functional-requirement/course-task-management.md#fr-task-003), MUST đã duyệt | Remaining bằng estimate lúc tạo, không âm; planning/allocation không giảm effort. W8 sở hữu check-in thật. |
| R3 | [FR-TASK-004](../../../approved-application-docs/functional-requirement/course-task-management.md#fr-task-004), SHOULD đã duyệt; roadmap W4 có status | Pending/In Progress/Completed/Overdue. Projection/explicit complete theo W4-02/03 đã duyệt; AI không tự sửa. |
| R4 | [D-09 đã duyệt2026-12-15](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md) | Course preview mọi task; giữ completed, archive unfinished cùng course; effort/history giữ nguyên; atomic version/receipt, confirm lại impact, replay an toàn. |
| R5 | [Domain](../../../approved-application-docs/system-design/02-domain-model.md), [DB](../../../approved-application-docs/system-design/03-database-design.md), [API](../../../approved-application-docs/system-design/04-api-contract.md), shared design references | Same-owner composite FK, integer minutes/tenths, UTC, owner lock/version; contract W4 theo các quyết định đã duyệt trong plan. |
| R6 | [W3 handoff](../../dev-note/W3-courses/detail-design.md), [AGENTS](../../../../AGENTS.md) | Task provider thật, repository interfaces chứa query; service chỉ điều phối business/transaction; không bật integrated chỉ bằng test double. |
| R7 | Chỉ thị owner trong hội thoại2026-12-15 | Astra chỉ điều phối/review UI; tối đa3 Terra/Luna đồng thời. Skill W4-SK01 được duyệt và worker tạo skill được miễn trần theo owner. |

Manual estimate là baseline W4; assistance optional deferred theo W4-05, không tự gửi task text ra provider. D-06 reservation và D-13 privacy/deployment không được W4 tự giải quyết. W5 revision/reservation, W6 Apply, W8 ledger/correction và W9 summary/replan ngoài scope; giữ gate liên module, không tự đặt retention.
