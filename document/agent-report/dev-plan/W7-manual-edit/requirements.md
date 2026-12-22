# W7 · Root Requirements

[Chỉ mục](../W7-manual-edit.md)

[UC-07](../../../approved-application-docs/use-case/use-cases.md#uc-07-modify-study-plan) và [FR-MODIFY-001–002](../../../approved-application-docs/functional-requirement/plan-modification.md) yêu cầu thêm, đổi ngày/giờ, đổi task, xóa qua lịch và cảnh báo trùng bận. Các thao tác này giữ nguyên remaining của cả task cũ lẫn mới.

[BR-USER-001–005](../../../approved-application-docs/business-rule/user-control-rules.md) bảo vệ tên và deadline, yêu cầu xác nhận ghi đè, giữ ghim khi tự động lập lại lịch và để sinh viên quyết định Apply. Đối chiếu [BR-PLAN](../../../approved-application-docs/business-rule/scheduling-rules.md) khi kiểm tra khoảng giờ. Quyền sửa “bất kỳ” phiên nào cần xử lý cùng D-05 và lịch sử D-09.

[Roadmap W7–W9](../../../approved-application-docs/system-design/06-implementation-roadmap.md) đặt W6 trước cả hai nhánh. [Quyết định W5-01/02/04/05](../W5-planning-foundation/minor-adr.md) đã giới hạn cách bảo vệ phiên, reservation liên tuần và credit. Áp dụng [D-09 §3](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md) để giữ allocation tại lúc bắt đầu. Thuật toán replan và diff thuộc W9.
