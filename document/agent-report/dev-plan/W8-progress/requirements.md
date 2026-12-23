# W8 · Root Requirements

[Chỉ mục](../W8-progress.md)

[UC-08](../../../approved-application-docs/use-case/use-cases.md#uc-08-record-progress) yêu cầu lịch Active, đã đến giờ bắt đầu, ba kết quả, ước lượng còn lại khi học một phần, lý do tùy chọn khi bỏ lỡ và gợi ý tái lập lịch. [FR-PROGRESS-001–003](../../../approved-application-docs/functional-requirement/progress-tracking.md) phân biệt MUST hoàn thành một chạm và báo cáo dở dang/bỏ lỡ với SHOULD tổng kết ở góc lịch.

[BR-PROGRESS-001–004](../../../approved-application-docs/business-rule/progress-tracking-rules.md) và [FR-TASK-003](../../../approved-application-docs/functional-requirement/course-task-management.md#fr-task-003) ràng buộc effort, bảo vệ lịch sử và phần việc còn lại. D-09 chốt tỷ lệ hoàn thành, chưa chốt hiệu chỉnh theo D-04.

[Roadmap W7–W9](../../../approved-application-docs/system-design/06-implementation-roadmap.md) đặt W6 trước cả hai nhánh. [Quyết định W5-01/02/04/05](../W5-planning-foundation/minor-adr.md) đã giới hạn cách bảo vệ phiên, reservation liên tuần và credit. Áp dụng [D-09 §3](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md) để giữ allocation tại lúc bắt đầu. Thuật toán replan và diff thuộc W9.

Áp dụng [amendment W7-01](../W7-manual-edit/minor-adr.md#amendment-w7-01--f03-option-b--approved-2026-12-23) và [D-09 §3](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md#3-định-nghĩa-tỷ-lệ-hoàn-thành) để phân biệt phiên gốc và phiên thay thế khi dời phiên đã kết thúc sang tương lai.
